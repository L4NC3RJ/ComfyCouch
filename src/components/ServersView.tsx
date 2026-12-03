import React, { useState } from 'react';
import {
  Plus,
  Trash2,
  Server,
  HardDrive,
  RefreshCw,
  Download,
  Upload,
  FileText,
  CheckCircle2,
  AlertTriangle,
} from 'lucide-react';
import type { ComfyServerProfile, ComfySystemStats } from '../types/studio';

interface ServersViewProps {
  servers: ComfyServerProfile[];
  activeServerId: string | null;
  onSelectServer: (id: string) => void;
  onAddServer: (server: ComfyServerProfile) => void;
  onDeleteServer: (id: string) => void;
  onTestServer: (server: ComfyServerProfile) => Promise<void>;
  onFreeVram: (server: ComfyServerProfile) => Promise<void>;
  systemStats: ComfySystemStats | null;
  serverMessage: string | null;
  onExportBackup: () => void;
  onImportBackup: (json: string) => void;
}

function formatBytes(bytes?: number): string {
  if (!bytes) return '0 GB';
  return `${(bytes / 1024 ** 3).toFixed(1)} GB`;
}

export const ServersView: React.FC<ServersViewProps> = ({
  servers,
  activeServerId,
  onSelectServer,
  onAddServer,
  onDeleteServer,
  onTestServer,
  onFreeVram,
  systemStats,
  serverMessage,
  onExportBackup,
  onImportBackup,
}) => {
  const [name, setName] = useState('');
  const [url, setUrl] = useState('http://127.0.0.1:8188');
  const [authType, setAuthType] = useState<ComfyServerProfile['authType']>('none');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [token, setToken] = useState('');
  const [testingId, setTestingId] = useState<string | null>(null);
  const [licenseText, setLicenseText] = useState<string | null>(null);

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !url.trim()) return;
    onAddServer({
      id: `srv-${Date.now()}`,
      name: name.trim(),
      url: url.trim(),
      authType,
      username: authType === 'basic' ? username : undefined,
      password: authType === 'basic' ? password : undefined,
      token: authType === 'bearer' || authType === 'apikey' ? token : undefined,
      autoConnect: false,
      status: 'unknown',
    });
    setName('');
    setPassword('');
    setToken('');
  };

  const handleBackupUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        onImportBackup(reader.result);
      }
    };
    reader.readAsText(file);
  };

  const openLicense = async () => {
    try {
      const res = await fetch('/api/license');
      const data = (await res.json()) as { license: string };
      setLicenseText(data.license);
    } catch {
      setLicenseText('GNU General Public License v3.0 (GPL-3.0)');
    }
  };

  return (
    <div className="space-y-6">
      {serverMessage && (
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-4 py-2.5 text-xs text-slate-700 dark:text-slate-200">
          {serverMessage}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Saved Servers List */}
        <div className="lg:col-span-7 space-y-4">
          <div className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
              <Server className="w-4 h-4 text-indigo-500" />
              ComfyUI Server Profiles
            </h2>

            <div className="space-y-2.5">
              {servers.map((srv) => {
                const isActive = srv.id === activeServerId;
                return (
                  <div
                    key={srv.id}
                    className={`rounded-lg border p-3.5 flex flex-wrap items-center justify-between gap-3 ${
                      isActive
                        ? 'border-indigo-500 bg-indigo-50/40 dark:bg-indigo-950/30'
                        : 'border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950'
                    }`}
                  >
                    <div className="space-y-1 min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                          {srv.name}
                        </span>
                        {srv.status === 'connected' ? (
                          <span className="inline-flex items-center gap-1 text-[11px] text-emerald-600 dark:text-emerald-400">
                            <CheckCircle2 className="w-3 h-3" />
                            Connected
                          </span>
                        ) : srv.status === 'unreachable' ? (
                          <span className="inline-flex items-center gap-1 text-[11px] text-amber-600 dark:text-amber-400">
                            <AlertTriangle className="w-3 h-3" />
                            Unreachable
                          </span>
                        ) : null}
                      </div>
                      <div className="text-xs font-mono text-slate-500 dark:text-slate-400 truncate">
                        {srv.url} · auth: {srv.authType}
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        onClick={async () => {
                          setTestingId(srv.id);
                          await onTestServer(srv);
                          setTestingId(null);
                        }}
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
                      >
                        <RefreshCw className={`w-3 h-3 ${testingId === srv.id ? 'animate-spin' : ''}`} />
                        Test
                      </button>
                      <button
                        type="button"
                        onClick={() => onSelectServer(srv.id)}
                        className={`px-3 py-1.5 text-xs font-medium rounded-md ${
                          isActive
                            ? 'bg-indigo-600 text-white'
                            : 'border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800'
                        }`}
                      >
                        {isActive ? 'Selected' : 'Use Server'}
                      </button>
                      <button
                        type="button"
                        onClick={() => onDeleteServer(srv.id)}
                        className="p-1.5 text-slate-400 hover:text-rose-500"
                        title="Remove server"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Live System Stats & VRAM Meters (ComfyChair feature) */}
          <div className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
                <HardDrive className="w-4 h-4 text-indigo-500" />
                Server Telemetry & VRAM
              </h3>
              {activeServerId && (
                <button
                  type="button"
                  onClick={() => {
                    const srv = servers.find((s) => s.id === activeServerId);
                    if (srv) void onFreeVram(srv);
                  }}
                  className="px-3 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  Free VRAM & Unload Models
                </button>
              )}
            </div>

            {!systemStats ? (
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Test or connect to a running ComfyUI server to inspect OS, PyTorch, RAM, and GPU VRAM meters.
              </p>
            ) : (
              <div className="space-y-3 text-xs">
                <div className="text-slate-600 dark:text-slate-300 font-mono">
                  ComfyUI {systemStats.system?.comfyui_version ?? '—'} · PyTorch{' '}
                  {systemStats.system?.pytorch_version ?? '—'} · {systemStats.system?.os ?? '—'}
                </div>
                {systemStats.system?.ram_total && (
                  <div className="space-y-1">
                    <div className="flex justify-between font-mono tabular-nums">
                      <span>System RAM</span>
                      <span>
                        {formatBytes(systemStats.system.ram_total - (systemStats.system.ram_free ?? 0))} /{' '}
                        {formatBytes(systemStats.system.ram_total)}
                      </span>
                    </div>
                    <div className="h-2 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                      <div
                        className="h-full bg-indigo-600"
                        style={{
                          width: `${Math.round(
                            ((systemStats.system.ram_total - (systemStats.system.ram_free ?? 0)) /
                              systemStats.system.ram_total) *
                              100
                          )}%`,
                        }}
                      />
                    </div>
                  </div>
                )}
                {systemStats.devices?.map((dev, i) => (
                  <div key={i} className="space-y-1">
                    <div className="flex justify-between font-mono tabular-nums">
                      <span>{dev.name}</span>
                      <span>
                        {formatBytes(dev.vram_total - dev.vram_free)} / {formatBytes(dev.vram_total)}
                      </span>
                    </div>
                    <div className="h-2 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                      <div
                        className="h-full bg-emerald-600"
                        style={{
                          width: `${Math.round(((dev.vram_total - dev.vram_free) / Math.max(1, dev.vram_total)) * 100)}%`,
                        }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Add Server Form + Backup & License */}
        <div className="lg:col-span-5 space-y-4">
          <form
            onSubmit={handleCreate}
            className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3"
          >
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">Add ComfyUI Server</h3>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Server label (e.g. Tailscale RTX 4090)"
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
            />
            <input
              type="url"
              value={url}
              onChange={(e) => setUrl(e.target.value)}
              placeholder="https://comfy.example.com or http://127.0.0.1:8188"
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs font-mono"
            />
            <select
              value={authType}
              onChange={(e) => setAuthType(e.target.value as ComfyServerProfile['authType'])}
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
            >
              <option value="none">No Authentication</option>
              <option value="basic">HTTP Basic Auth</option>
              <option value="bearer">Bearer Token</option>
              <option value="apikey">API Key (X-API-Key)</option>
            </select>

            {authType === 'basic' && (
              <div className="grid grid-cols-2 gap-2">
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="Username"
                  className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
                />
                <input
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Password"
                  className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
                />
              </div>
            )}

            {(authType === 'bearer' || authType === 'apikey') && (
              <input
                type="password"
                value={token}
                onChange={(e) => setToken(e.target.value)}
                placeholder="Secret token / API key"
                className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs font-mono"
              />
            )}

            <button
              type="submit"
              className="w-full inline-flex items-center justify-center gap-1.5 px-4 py-2 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500"
            >
              <Plus className="w-3.5 h-3.5" />
              Save Server Profile
            </button>
          </form>

          {/* ComfyChair Backup & GPL-3.0 License */}
          <div className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Backup & Open-Source License
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Export server URLs, workflows, and prompt library (passwords & tokens omitted).
            </p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={onExportBackup}
                className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <Download className="w-3.5 h-3.5" />
                Export Config
              </button>
              <label className="cursor-pointer inline-flex items-center gap-1.5 px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800">
                <Upload className="w-3.5 h-3.5" />
                Restore Backup
                <input type="file" accept="application/json" onChange={handleBackupUpload} className="hidden" />
              </label>
              <button
                type="button"
                onClick={openLicense}
                className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <FileText className="w-3.5 h-3.5" />
                GPL-3.0 License
              </button>
            </div>
          </div>
        </div>
      </div>

      {licenseText && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 flex items-center justify-center p-4">
          <div className="w-full max-w-3xl max-h-[82vh] rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 flex flex-col overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200 dark:border-slate-800">
              <h3 className="text-sm font-semibold">GNU General Public License v3.0</h3>
              <button
                type="button"
                onClick={() => setLicenseText(null)}
                className="px-3 py-1 text-xs rounded border border-slate-200 dark:border-slate-700"
              >
                Close
              </button>
            </div>
            <pre className="p-4 overflow-auto text-xs font-mono text-slate-700 dark:text-slate-300 whitespace-pre-wrap">
              {licenseText}
            </pre>
          </div>
        </div>
      )}
    </div>
  );
};
