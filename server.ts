import express, { type Request, type Response } from 'express';
import path from 'node:path';
import fs from 'node:fs/promises';
import net from 'node:net';
import dns from 'node:dns/promises';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
const PORT = Number(process.env.PORT) || 3000;
const isProd = process.env.NODE_ENV === 'production';

app.use(express.json({ limit: '50mb' }));

interface ServerTarget {
  url: string;
  authType?: 'none' | 'basic' | 'bearer' | 'apikey';
  username?: string;
  password?: string;
  token?: string;
}

function normalizeServerUrl(rawUrl: string): URL {
  let trimmed = (rawUrl || '').trim().replace(/\/+$/, '');
  if (trimmed && !/^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//.test(trimmed)) {
    trimmed = `http://${trimmed}`;
  }
  const parsed = new URL(trimmed);
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Workstation URL must use http:// or https://');
  }
  return parsed;
}

function buildAuthHeaders(target: ServerTarget): Record<string, string> {
  const headers: Record<string, string> = {};
  if (target.authType === 'basic' && (target.username || target.password)) {
    const creds = Buffer.from(`${target.username ?? ''}:${target.password ?? ''}`).toString('base64');
    headers['Authorization'] = `Basic ${creds}`;
  } else if (target.authType === 'bearer' && target.token) {
    headers['Authorization'] = `Bearer ${target.token}`;
  } else if (target.authType === 'apikey' && target.token) {
    headers['X-API-Key'] = target.token;
    headers['Authorization'] = `Bearer ${target.token}`;
  }
  return headers;
}

async function proxyJson(
  target: ServerTarget,
  endpoint: string,
  method: 'GET' | 'POST' = 'GET',
  body?: unknown,
  timeoutMs = 12000
): Promise<{ ok: boolean; status: number; data: unknown }> {
  const baseUrl = normalizeServerUrl(target.url);
  const url = new URL(endpoint, `${baseUrl.origin}${baseUrl.pathname.replace(/\/$/, '')}/`).toString();
  const headers: Record<string, string> = {
    ...buildAuthHeaders(target),
  };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const response = await fetch(url, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(timeoutMs),
  });

  const text = await response.text();
  let parsed: unknown = text;
  try {
    parsed = text ? JSON.parse(text) : {};
  } catch {
    // Keep raw text when response is not JSON
  }

  return {
    ok: response.ok,
    status: response.status,
    data: parsed,
  };
}

function probeTcpPort(
  host: string,
  port: number,
  timeoutMs = 2200
): Promise<{ open: boolean; hostResponded: boolean; latencyMs: number | null; code?: string }> {
  return new Promise((resolve) => {
    const start = Date.now();
    const socket = new net.Socket();
    let settled = false;

    const finish = (result: { open: boolean; hostResponded: boolean; latencyMs: number | null; code?: string }) => {
      if (settled) return;
      settled = true;
      socket.destroy();
      resolve(result);
    };

    socket.setTimeout(timeoutMs);
    socket.once('connect', () => {
      finish({ open: true, hostResponded: true, latencyMs: Date.now() - start });
    });
    socket.once('timeout', () => {
      finish({ open: false, hostResponded: false, latencyMs: null, code: 'ETIMEDOUT' });
    });
    socket.once('error', (err: NodeJS.ErrnoException) => {
      // ECONNREFUSED means the computer at that IP actively rejected the port (computer is there!)
      const hostResponded = err.code === 'ECONNREFUSED';
      finish({
        open: false,
        hostResponded,
        latencyMs: hostResponded ? Date.now() - start : null,
        code: err.code,
      });
    });

    socket.connect(port, host);
  });
}

async function pingHostIp(host: string): Promise<{
  reachable: boolean;
  resolvedIp: string | null;
  latencyMs: number | null;
  method: 'icmp' | 'tcp-probe' | 'dns-fail' | 'none';
}> {
  let resolvedIp: string | null = null;
  if (net.isIP(host)) {
    resolvedIp = host;
  } else {
    try {
      const lookup = await dns.lookup(host);
      resolvedIp = lookup.address;
    } catch {
      return { reachable: false, resolvedIp: null, latencyMs: null, method: 'dns-fail' };
    }
  }

  // Stage 1: ICMP ping check
  try {
    const start = Date.now();
    const { stdout } = await execFileAsync('ping', ['-c', '1', '-W', '2', resolvedIp], { timeout: 3000 });
    const timeMatch = stdout.match(/time[=<]([\d.]+)\s*ms/i);
    const latencyMs = timeMatch ? Math.round(parseFloat(timeMatch[1]) * 10) / 10 : Date.now() - start;
    return { reachable: true, resolvedIp, latencyMs, method: 'icmp' };
  } catch {
    // ICMP may be disabled by container capabilities or host firewall; fallback to TCP host reachability probe
  }

  return { reachable: false, resolvedIp, latencyMs: null, method: 'none' };
}

app.get('/api/health', (_req: Request, res: Response) => {
  res.json({ status: 'ok', runtime: 'nodejs' });
});

app.get('/api/license', async (_req: Request, res: Response) => {
  try {
    const content = await fs.readFile(path.join(__dirname, 'LICENSE'), 'utf-8');
    res.json({ license: content });
  } catch {
    res.json({ license: 'GNU General Public License v3.0 (GPL-3.0)' });
  }
});

app.post('/api/comfy/diagnose', async (req: Request, res: Response) => {
  const { server } = req.body as { server?: ServerTarget };
  if (!server?.url) {
    res.status(400).json({
      host: '',
      resolvedIp: null,
      port: 8188,
      hostReachable: false,
      pingLatencyMs: null,
      pingMethod: 'none',
      portOpen: false,
      comfyConfigured: false,
      outcome: 'invalid_url',
      message: 'Enter a valid IP address, hostname, or ComfyUI URL.',
    });
    return;
  }

  let parsedUrl: URL;
  try {
    parsedUrl = normalizeServerUrl(server.url);
  } catch (err) {
    res.status(400).json({
      host: server.url,
      resolvedIp: null,
      port: 8188,
      hostReachable: false,
      pingLatencyMs: null,
      pingMethod: 'none',
      portOpen: false,
      comfyConfigured: false,
      outcome: 'invalid_url',
      message: err instanceof Error ? err.message : 'Invalid workstation URL',
    });
    return;
  }

  const host = parsedUrl.hostname;
  const port = Number(parsedUrl.port) || (parsedUrl.protocol === 'https:' ? 443 : 80);

  // Stage 1: Ping IP / hostname
  const ping = await pingHostIp(host);
  if (ping.method === 'dns-fail') {
    res.json({
      host,
      resolvedIp: null,
      port,
      hostReachable: false,
      pingLatencyMs: null,
      pingMethod: 'dns-fail',
      portOpen: false,
      comfyConfigured: false,
      outcome: 'host_unreachable',
      message: `Could not resolve hostname "${host}". Verify the IP address or computer name.`,
    });
    return;
  }

  const targetIp = ping.resolvedIp || host;

  // Stage 2: Test the configured ComfyUI port
  const targetProbe = await probeTcpPort(targetIp, port, 2500);
  let hostReachable = ping.reachable || targetProbe.hostResponded;
  let pingLatencyMs = ping.latencyMs ?? targetProbe.latencyMs;
  let pingMethod: 'icmp' | 'tcp-probe' | 'none' = ping.reachable
    ? 'icmp'
    : targetProbe.hostResponded
    ? 'tcp-probe'
    : 'none';

  // If ICMP was blocked and target port timed out, probe common host ports to detect if the computer itself is online
  if (!hostReachable) {
    const commonPorts = [22, 445, 80, 443, 3389].filter((p) => p !== port);
    const probes = await Promise.all(commonPorts.map((p) => probeTcpPort(targetIp, p, 1200)));
    const respondedProbe = probes.find((p) => p.hostResponded);
    if (respondedProbe) {
      hostReachable = true;
      pingLatencyMs = respondedProbe.latencyMs;
      pingMethod = 'tcp-probe';
    }
  }

  if (!hostReachable) {
    res.json({
      host,
      resolvedIp: ping.resolvedIp,
      port,
      hostReachable: false,
      pingLatencyMs: null,
      pingMethod,
      portOpen: false,
      comfyConfigured: false,
      outcome: 'host_unreachable',
      message: `No ping or network response from ${host}${
        ping.resolvedIp && ping.resolvedIp !== host ? ` (${ping.resolvedIp})` : ''
      }. Check that the computer is powered on and reachable from this environment.`,
    });
    return;
  }

  if (!targetProbe.open) {
    res.json({
      host,
      resolvedIp: ping.resolvedIp,
      port,
      hostReachable: true,
      pingLatencyMs,
      pingMethod,
      portOpen: false,
      comfyConfigured: false,
      outcome: 'host_only_port_closed',
      message: `The computer at ${host} is there, but port ${port} is not responding. ComfyUI might not be installed, configured, set to port ${port}, or simply not turned on.`,
    });
    return;
  }

  // Stage 3: Verify ComfyUI API actually responds on that open port
  try {
    const statsResult = await proxyJson(server, 'system_stats', 'GET', undefined, 5000);
    if (statsResult.status === 401 || statsResult.status === 403) {
      res.json({
        host,
        resolvedIp: ping.resolvedIp,
        port,
        hostReachable: true,
        pingLatencyMs,
        pingMethod,
        portOpen: true,
        comfyConfigured: false,
        outcome: 'auth_failed',
        message: `The computer at ${host} and port ${port} responded, but authentication failed (HTTP ${statsResult.status}). Check your credentials or API token.`,
      });
      return;
    }

    const dataObj = statsResult.data as { system?: { comfyui_version?: string } } | null;
    if (!statsResult.ok || !dataObj || typeof dataObj !== 'object' || !('system' in dataObj)) {
      res.json({
        host,
        resolvedIp: ping.resolvedIp,
        port,
        hostReachable: true,
        pingLatencyMs,
        pingMethod,
        portOpen: true,
        comfyConfigured: false,
        outcome: 'port_open_not_comfyui',
        message: `The computer at ${host} is there and port ${port} is open, but it did not respond as ComfyUI. ComfyUI might not be installed or configured on that port.`,
      });
      return;
    }

    res.json({
      host,
      resolvedIp: ping.resolvedIp,
      port,
      hostReachable: true,
      pingLatencyMs,
      pingMethod,
      portOpen: true,
      comfyConfigured: true,
      outcome: 'connected',
      message: `Computer reachable and ComfyUI ${dataObj.system?.comfyui_version ?? ''} is active on ${host}:${port}.`,
      stats: statsResult.data,
    });
  } catch {
    res.json({
      host,
      resolvedIp: ping.resolvedIp,
      port,
      hostReachable: true,
      pingLatencyMs,
      pingMethod,
      portOpen: true,
      comfyConfigured: false,
      outcome: 'port_open_not_comfyui',
      message: `The computer at ${host} is there and port ${port} accepted a connection, but ComfyUI did not respond cleanly over ${parsedUrl.protocol.replace(':', '')}.`,
    });
  }
});

app.post('/api/comfy/stats', async (req: Request, res: Response) => {
  try {
    const { server } = req.body as { server: ServerTarget };
    const result = await proxyJson(server, 'system_stats', 'GET', undefined, 8000);
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to reach ComfyUI server';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/object-info', async (req: Request, res: Response) => {
  try {
    const { server } = req.body as { server: ServerTarget };
    const result = await proxyJson(server, 'object_info', 'GET', undefined, 15000);
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to load node object_info';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/queue', async (req: Request, res: Response) => {
  try {
    const { server } = req.body as { server: ServerTarget };
    const result = await proxyJson(server, 'queue', 'GET', undefined, 8000);
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to fetch queue';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/queue-action', async (req: Request, res: Response) => {
  try {
    const { server, action, deleteIds } = req.body as {
      server: ServerTarget;
      action: 'interrupt' | 'clear' | 'delete';
      deleteIds?: string[];
    };
    if (action === 'interrupt') {
      const result = await proxyJson(server, 'interrupt', 'POST', {});
      res.status(result.ok ? 200 : result.status).json(result.data);
      return;
    }
    if (action === 'clear') {
      const result = await proxyJson(server, 'queue', 'POST', { clear: true });
      res.status(result.ok ? 200 : result.status).json(result.data);
      return;
    }
    if (action === 'delete' && Array.isArray(deleteIds)) {
      const result = await proxyJson(server, 'queue', 'POST', { delete: deleteIds });
      res.status(result.ok ? 200 : result.status).json(result.data);
      return;
    }
    res.status(400).json({ error: 'Invalid queue action' });
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Queue action failed';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/prompt', async (req: Request, res: Response) => {
  try {
    const { server, prompt, clientId, front } = req.body as {
      server: ServerTarget;
      prompt: Record<string, unknown>;
      clientId?: string;
      front?: boolean;
    };
    const payload: Record<string, unknown> = {
      prompt,
      client_id: clientId || 'comfycouch-web',
    };
    if (front) payload.front = true;

    const result = await proxyJson(server, 'prompt', 'POST', payload, 15000);
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Prompt submission failed';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/history', async (req: Request, res: Response) => {
  try {
    const { server, promptId } = req.body as { server: ServerTarget; promptId?: string };
    const endpoint = promptId ? `history/${encodeURIComponent(promptId)}` : 'history';
    const result = await proxyJson(server, endpoint, 'GET', undefined, 10000);
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to fetch history';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/free', async (req: Request, res: Response) => {
  try {
    const { server, unloadModels, freeMemory } = req.body as {
      server: ServerTarget;
      unloadModels?: boolean;
      freeMemory?: boolean;
    };
    const result = await proxyJson(server, 'free', 'POST', {
      unload_models: unloadModels ?? true,
      free_memory: freeMemory ?? true,
    });
    res.status(result.ok ? 200 : result.status).json(result.data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unable to free server memory';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/upload', async (req: Request, res: Response) => {
  try {
    const { server, dataUrl, filename, subfolder, overwrite } = req.body as {
      server: ServerTarget;
      dataUrl: string;
      filename: string;
      subfolder?: string;
      overwrite?: boolean;
    };
    const baseUrl = normalizeServerUrl(server.url);
    const matches = dataUrl.match(/^data:([^;]+);base64,(.+)$/);
    if (!matches) {
      res.status(400).json({ error: 'Invalid base64 image data URL' });
      return;
    }

    const mimeType = matches[1];
    const buffer = Buffer.from(matches[2], 'base64');
    const form = new FormData();
    form.append('image', new Blob([buffer], { type: mimeType }), filename || 'input.png');
    if (subfolder) form.append('subfolder', subfolder);
    form.append('overwrite', String(overwrite ?? true));

    const url = new URL('upload/image', `${baseUrl.origin}${baseUrl.pathname.replace(/\/$/, '')}/`).toString();
    const response = await fetch(url, {
      method: 'POST',
      headers: buildAuthHeaders(server),
      body: form,
      signal: AbortSignal.timeout(20000),
    });

    const data = await response.json();
    res.status(response.ok ? 200 : response.status).json(data);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Image upload failed';
    res.status(502).json({ error: message });
  }
});

app.post('/api/comfy/view', async (req: Request, res: Response) => {
  try {
    const { server, filename, subfolder, type } = req.body as {
      server: ServerTarget;
      filename: string;
      subfolder?: string;
      type?: string;
    };
    const baseUrl = normalizeServerUrl(server.url);
    const viewUrl = new URL('view', `${baseUrl.origin}${baseUrl.pathname.replace(/\/$/, '')}/`);
    viewUrl.searchParams.set('filename', filename);
    if (subfolder) viewUrl.searchParams.set('subfolder', subfolder);
    viewUrl.searchParams.set('type', type || 'output');

    const response = await fetch(viewUrl.toString(), {
      headers: buildAuthHeaders(server),
      signal: AbortSignal.timeout(20000),
    });

    if (!response.ok) {
      res.status(response.status).json({ error: `ComfyUI returned ${response.status}` });
      return;
    }

    const contentType = response.headers.get('content-type') || 'image/png';
    const arrayBuffer = await response.arrayBuffer();
    const base64 = Buffer.from(arrayBuffer).toString('base64');
    res.json({ dataUrl: `data:${contentType};base64,${base64}`, contentType });
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Media retrieval failed';
    res.status(502).json({ error: message });
  }
});

async function startServer() {
  if (!isProd) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true, hmr: false, ws: false },
      appType: 'spa',
    });
    app.get('/@vite/client', (_req: Request, res: Response) => {
      res.type('application/javascript').send(`
const sheetsMap = new Map();
export function updateStyle(id, content) {
  let style = sheetsMap.get(id);
  if (!style) {
    style = document.createElement('style');
    style.setAttribute('type', 'text/css');
    style.setAttribute('data-vite-dev-id', id);
    style.textContent = content;
    document.head.appendChild(style);
    sheetsMap.set(id, style);
  } else if (style.textContent !== content) {
    style.textContent = content;
  }
}
export function removeStyle(id) {
  const style = sheetsMap.get(id);
  if (style) {
    style.remove();
    sheetsMap.delete(id);
  }
}
export function createHotContext() {
  return {
    data: {},
    accept() {},
    acceptExports() {},
    dispose() {},
    prune() {},
    decline() {},
    invalidate() {},
    on() {},
    off() {},
    send() {},
  };
}
export function injectQuery(url, queryToInject) {
  if (url[0] !== '.' && url[0] !== '/') return url;
  const pathname = url.replace(/[?#].*$/, '');
  const { search, hash } = new URL(url, 'http://vite.dev');
  return pathname + '?' + queryToInject + (search ? '&' + search.slice(1) : '') + (hash || '');
}
export class ErrorOverlay extends HTMLElement {}
`);
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.join(__dirname, 'dist');
    app.use(express.static(distDir));
    app.use((_req: Request, res: Response) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`ComfyCouch listening on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
