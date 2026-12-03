import express, { type Request, type Response } from 'express';
import path from 'node:path';
import fs from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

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
  const trimmed = (rawUrl || '').trim().replace(/\/+$/, '');
  const parsed = new URL(trimmed);
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Server URL must use http:// or https://');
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
