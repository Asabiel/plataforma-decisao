import { createServer } from 'node:http';
import { readFile, writeFile } from 'node:fs/promises';
import { basename, join } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';

const directory = process.argv[2];
if (!directory) {
  console.error('Uso: node rodada.mjs <diretorio-evidencia>');
  process.exit(1);
}

const runId = basename(directory);
const route = '/demo/' + runId;
const filePath = join(directory, 'rodada.json');

async function readSnapshotWithRetry() {
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      return await readFile(filePath);
    } catch (error) {
      if (error.code === 'ENOENT') {
        return JSON.stringify({ runId, closed: false, motors: [] });
      }
      if (attempt === 2) throw error;
      await sleep(15);
    }
  }
}

const server = createServer(async (req, res) => {
  if (req.method !== 'GET' || req.url !== route) return res.writeHead(404).end();
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Content-Type', 'application/json');
  try {
    res.end(await readSnapshotWithRetry());
  } catch {
    res.writeHead(503).end();
  }
});

server.listen(0, '127.0.0.1', async () => {
  const proxy = JSON.parse(await readFile(new URL('../apps/frontend/proxy.conf.json', import.meta.url), 'utf8'));
  proxy[route] = { target: 'http://127.0.0.1:' + server.address().port };
  await writeFile(join(directory, 'proxy.json'), JSON.stringify(proxy));
});
