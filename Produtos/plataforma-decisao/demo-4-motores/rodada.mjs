import { createServer } from 'node:http';
import { readFile, writeFile } from 'node:fs/promises';
import { basename, join } from 'node:path';

const directory = process.argv[2];
const runId = basename(directory);
const route = '/demo/' + runId;
const server = createServer(async (req, res) => {
  if (req.method !== 'GET' || req.url !== route) return res.writeHead(404).end();
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Content-Type', 'application/json');
  try {
    res.end(await readFile(join(directory, 'rodada.json')));
  } catch (error) {
    if (error.code !== 'ENOENT') return res.writeHead(503).end();
    res.end(JSON.stringify({ runId, closed: false, motors: [] }));
  }
});
server.listen(0, '127.0.0.1', async () => {
  const proxy = JSON.parse(await readFile(new URL('../apps/frontend/proxy.conf.json', import.meta.url), 'utf8'));
  proxy[route] = { target: 'http://127.0.0.1:' + server.address().port };
  await writeFile(join(directory, 'proxy.json'), JSON.stringify(proxy));
});
