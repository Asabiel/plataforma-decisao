// Ensaio local. Os serviços auxiliares e o namespace pertencem apenas a esta execução.
import { execFile, spawn } from 'node:child_process';
import { promisify } from 'node:util';
import { randomUUID } from 'node:crypto';
import { mkdir, readFile, readdir, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { finished } from 'node:stream/promises';

const exec = promisify(execFile);
const root = resolve(import.meta.dirname, '..');
const run = 'pd-ha-' + randomUUID().slice(0, 8);
const dir = resolve(root, 'evidencias-revalidacao', run);
const context = 'kind-pd-cluster';
const base = 'pd-kie-engine-runtime:k8s-test';
const broker = run + '-kafka';
const mongo = run + '-mongo';
const control = run + '-control';
const workers = [];
const containers = [];
const images = [];
const report = { run, context, targets: [], passed: false };
let namespaceCreated = false;
let controlUrl;

async function command(bin, args, input) {
  const job = exec(bin, args, { cwd: root, windowsHide: true, timeout: 240000, maxBuffer: 4_000_000 });
  job.child.stdin.end(input);
  return (await job).stdout.trim();
}
const docker = (...args) => command('docker', args);
const kubectl = (...args) => command('kubectl', ['--context', context, ...args]);
const kube = (...args) => kubectl('-n', run, ...args);
const address = name => docker('inspect', '--format', '{{.NetworkSettings.Networks.kind.IPAddress}}', name);

async function jar(module) {
  const folder = resolve(root, 'apps/backend', module, 'target');
  const jars = (await readdir(folder)).filter(name => name.endsWith('.jar') && name.startsWith(module + '-'));
  if (jars.length !== 1) throw new Error('Empacote um JAR de ' + module);
  return resolve(folder, jars[0]);
}

async function start(name, ...args) {
  await docker('run', '-d', '--rm', '--name', name, ...args);
  containers.push(name);
}

// A imagem local fornece o JRE. O código executado vem dos JARs do checkout.
async function loadRuntime(module) {
  const image = run + '-' + module + ':local';
  const temp = await docker('create', base);
  try {
    await docker('cp', await jar(module), temp + ':/app/app.jar');
    await docker('commit', temp, image);
    images.push(image);
  } finally {
    await docker('rm', temp);
  }
  for (const worker of workers) {
    const save = spawn('docker', ['save', image], { windowsHide: true });
    const load = spawn('docker', ['exec', '-i', worker, 'ctr', '-n', 'k8s.io', 'images', 'import', '-'],
      { windowsHide: true, stdio: ['pipe', 'ignore', 'inherit'] });
    save.stdout.pipe(load.stdin);
    const done = child => new Promise((ok, fail) => {
      child.once('error', fail);
      child.once('close', code => code === 0 ? ok() : fail(new Error('Falha na transferência da imagem ' + image)));
    });
    await Promise.all([done(save), done(load), finished(load.stdin)]);
  }
  return image;
}

async function request(url, method = 'GET', body) {
  const args = ['exec', '-i', workers[0], 'curl', '-fsS', '--max-time', method === 'GET' ? '3' : '20', '-X', method];
  if (body) args.push('-H', 'Content-Type: application/json', '-H', 'Idempotency-Key: ' + randomUUID(), '--data-binary', '@-');
  return JSON.parse(await command('docker', [...args, url], JSON.stringify(body)));
}

async function prepare() {
  const nodes = JSON.parse(await kubectl('get', 'nodes', '-o', 'json')).items;
  for (const node of nodes) {
    if (/^pd-cluster-worker\d*$/.test(node.metadata.name) &&
        node.status.conditions.some(c => c.type === 'Ready' && c.status === 'True')) workers.push(node.metadata.name);
  }
  if (workers.length < 2) throw new Error('São necessários dois workers Kind prontos');
  await kubectl('create', 'namespace', run);
  namespaceCreated = true;
  const kafka = {
    NODE_ID: '1', PROCESS_ROLES: 'broker,controller', CONTROLLER_QUORUM_VOTERS: '1@localhost:9093',
    LISTENERS: 'PLAINTEXT://0.0.0.0:9092,CONTROLLER://localhost:9093',
    ADVERTISED_LISTENERS: 'PLAINTEXT://' + broker + ':9092',
    LISTENER_SECURITY_PROTOCOL_MAP: 'PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT',
    CONTROLLER_LISTENER_NAMES: 'CONTROLLER', INTER_BROKER_LISTENER_NAME: 'PLAINTEXT',
    OFFSETS_TOPIC_REPLICATION_FACTOR: '1', GROUP_INITIAL_REBALANCE_DELAY_MS: '0'
  };
  await start(broker, '--network', 'kind', ...Object.entries(kafka).flatMap(([key, val]) => ['-e', 'KAFKA_' + key + '=' + val]), 'apache/kafka:4.2.2');
  await start(mongo, '--network', 'container:' + broker, 'mongo:8', '--bind_ip', '127.0.0.1');
  await start(control, '--network', 'container:' + broker, '-v', (await jar('control-plane')) + ':/app/app.jar:ro',
    '-e', 'SPRING_PROFILES_ACTIVE=local', '-e', 'MONGO_URI=mongodb://127.0.0.1:27017/pd_ha',
    '-e', 'JAVA_TOOL_OPTIONS=-Xmx650m', base);
  controlUrl = 'http://' + await address(broker) + ':8080';
  for (let i = 0; i < 80; i++) {
    try {
      if ((await request(controlUrl + '/actuator/health')).status === 'UP') return;
    } catch { /* Inicialização do Spring */ }
    await sleep(1000);
  }
  throw new Error('O Control Plane isolado não ficou pronto');
}

async function deploy(module, key) {
  const folder = 'infra/k8s/base/' + module + '/';
  const image = await loadRuntime(module);
  const objects = [];
  for (const file of ['configmap', 'service', 'pdb', 'deployment']) {
    const obj = JSON.parse(await kube('create', '--dry-run=client', '-f', folder + file + '.yaml', '-o', 'json'));
    if (file === 'configmap') Object.assign(obj.data, {
      ENGINE_KEY: key, CONTROL_PLANE_URL: controlUrl, KAFKA_BOOTSTRAP_SERVERS: broker + ':9092'
    });
    if (file === 'deployment') {
      const spec = obj.spec.template.spec;
      spec.hostAliases = [{ ip: await address(broker), hostnames: [broker] }];
      spec.containers[0].image = image;
      spec.containers[0].imagePullPolicy = 'Never';
      spec.topologySpreadConstraints[0].whenUnsatisfiable = 'DoNotSchedule';
    }
    objects.push(obj);
  }
  await command('kubectl', ['--context', context, '-n', run, 'create', '-f', '-'],
    JSON.stringify({ apiVersion: 'v1', kind: 'List', items: objects }));
  await kube('rollout', 'status', 'deployment/' + module, '--timeout=150s');
  const svc = JSON.parse(await kube('get', 'service', module, '-o', 'json'));
  return 'http://' + svc.spec.clusterIP + ':8081/api/v1/evaluate';
}
async function exercise(dmn) {
  const module = dmn ? 'kie-engine-runtime' : 'engine-runtime';
  const key = dmn ? 'credito-scorecard-dmn' : 'elegibilidade-credito-pf';
  const folder = resolve(root, 'exemplos', dmn ? 'dmn' : '', key);
  const api = controlUrl + '/api/v1/' + (dmn ? 'kie-engines' : 'engines');
  const target = { module, key, replicas: [], phases: [] };
  report.targets.push(target);
  console.log('Preparando', module);
  await request(api, 'POST', JSON.parse(await readFile(resolve(folder, 'engine.json'), 'utf8')));
  const draft = dmn ? { dmnXml: await readFile(resolve(folder, 'model.dmn'), 'utf8') } :
    JSON.parse(await readFile(resolve(folder, 'draft.json'), 'utf8'));
  const save = () => request(api + '/' + key + '/draft', 'PUT', draft);
  const publish = version => request(api + '/' + key + '/publish', 'POST',
    { expectedDraftVersion: version, releaseNotes: run });
  const first = await save();
  await publish(first.version);
  const service = await deploy(module, key);
  const pods = JSON.parse(await kube('get', 'pods', '-l', 'app.kubernetes.io/name=' + module, '-o', 'json')).items;
  if (new Set(pods.map(p => p.spec.nodeName)).size < 2) throw new Error('Réplicas no mesmo nó');
  draft.version = (await request(api + '/' + key + '/draft')).version;
  if (dmn) draft.dmnXml = draft.dmnXml.replace('</definitions>', '<!-- v2 --></definitions>');
  else draft.rules[0].description = run;
  const second = await save();
  const startTime = performance.now();
  const version = (await publish(second.version)).versionNumber;
  if (version !== 2) throw new Error('Versão inesperada ' + version);
  for (const pod of pods) target.replicas.push({ pod: pod.metadata.name, node: pod.spec.nodeName, ms: null });
  await Promise.all(pods.map(async (pod, i) => {
    while (performance.now() - startTime < 20000) {
      const info = await request('http://' + pod.status.podIP + ':8081/api/v1/runtime/info');
      if (info.activeVersion === version) {
        target.replicas[i].ms = Math.ceil(performance.now() - startTime);
        return;
      }
      await sleep(100);
    }
  }));
  console.log('Ativação por réplica', target.replicas);
  const payload = dmn
    ? { input: { idade: 34, rendaMensal: 12000, relacionamentoMeses: 48, produtosAtivos: ['CONTA_CORRENTE', 'INVESTIMENTOS'] }, decisionNames: [] }
    : { input: { score: 820, rendaMensal: 9500, comprometimentoRenda: 0.22, negativado: false, faixaIdade: '30_A_45', produtosAtivos: ['CONTA_CORRENTE'] } };
  async function phase(name, action) {
    const stats = { name, samples: 0, errors: 0 };
    target.phases.push(stats);
    let running = true;
    async function sample() {
      do {
        stats.samples++;
        try {
          const result = await request(service, 'POST', payload);
          if (result.ruleVersion !== version || (dmn ? result.hasErrors !== false : !result.matched)) {
            throw new Error('Versão ou resultado inesperado');
          }
        } catch (error) {
          stats.errors++;
          stats.firstError ??= error.message;
        }
        await sleep(100);
      } while (running);
    }
    const traffic = sample();
    try { await action(); }
    finally {
      running = false;
      await traffic;
      console.log(stats);
    }
  }
  await phase('rolling-update', async () => {
    await kube('rollout', 'restart', 'deployment/' + module);
    await kube('rollout', 'status', 'deployment/' + module, '--timeout=180s');
  });
  await docker('pause', control);
  try {
    await phase('controle-indisponivel', () => sleep(10000));
  } finally {
    await docker('unpause', control);
  }
  await kube('scale', 'deployment/' + module, '--replicas=0');
}

await mkdir(dir, { recursive: true });
console.log('Ensaio', run);
try {
  await prepare();
  await exercise(false);
  await exercise(true);
  report.passed = report.targets.every(t => t.replicas.every(r => r.ms !== null && r.ms < 5000)
    && t.phases.every(p => p.samples > 0 && p.errors === 0));
  if (!report.passed) process.exitCode = 1;
} catch (error) {
  report.error = error.message;
  console.error(error.message);
  process.exitCode = 1;
  for (const name of containers) {
    await writeFile(resolve(dir, name + '.log'), await docker('logs', '--tail', '100', name).catch(() => ''));
  }
  if (namespaceCreated) console.error(await kube('get', 'pods', '-o', 'wide').catch(() => ''));
} finally {
  await writeFile(resolve(dir, 'continuidade.json'), JSON.stringify(report, null, 2));
  const cleanup = async job => {
    try { await job; } catch (err) { console.error(err.message); process.exitCode = 1; }
  };
  if (namespaceCreated) await cleanup(kubectl('delete', 'namespace', run, '--timeout=120s'));
  for (const name of containers.reverse()) await cleanup(docker('rm', '-f', name));
  for (const image of images) {
    for (const worker of workers) await cleanup(docker('exec', worker, 'crictl', 'rmi', image));
    await cleanup(docker('image', 'rm', image));
  }
}
