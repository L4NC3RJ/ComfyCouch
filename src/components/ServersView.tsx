import React, { useEffect, useState } from 'react';
import {
  Server,
  Plus,
  Trash2,
  RefreshCw,
  Check,
  Cpu,
  HardDrive,
  Download,
  Upload,
  FileText,
  Wifi,
  AlertTriangle,
  WifiOff,
  Loader2,
  Activity,
} from 'lucide-react';
import type {
  ComfyServerProfile,
  ComfySystemStats,
  ExecutionBackend,
  WorkstationDiagnosis,
} from '../types/studio';

interface ServersViewProps {
  servers: ComfyServerProfile[];
  activeServerId: string;
  backend: ExecutionBackend;
  systemStats: ComfySystemStats | null;
  testingServerId: string | null;
  onSelectBackend: (backend: ExecutionBackend) => void;
  onSelectServer: (id: string) => void;
  onAddServer: (server: ComfyServerProfile, initialDiagnosis?: WorkstationDiagnosis | null) => void;
  onDeleteServer: (id: string) => void;
  onTestServer: (server: ComfyServerProfile) => Promise<void>;
  onDiagnoseTarget: (server: Pick<ComfyServerProfile, 'url' | 'authType' | 'username' | 'password' | 'token'>) => Promise<WorkstationDiagnosis>;
  onFreeMemory: () => Promise<void>;
  onExportBackup: () => void;
  onImportBackup: (jsonText: string) => { ok: boolean; message: string };
}

function buildTargetUrl(protocol: 'http' | 'https', rawHost: string, rawPort: string): string {
  let cleanHost = rawHost.trim().replace(/\/+$/, '');
  if (/^https?:\/\//i.test(cleanHost)) {
    return cleanHost;
  }
  const hasExplicitPort = /:\d+$/.test(cleanHost);
  if (hasExplicitPort) {
    return `${protocol}://${cleanHost}`;
  }
  const cleanPort = rawPort.trim().replace(/[^0-9]/g, '');
  if (!cleanHost) return '';
  return cleanPort ? `${protocol}://${cleanHost}:${cleanPort}` : `${protocol}://${cleanHost}`;
}

export const ServersView: React.FC<ServersViewProps> = ({
  servers,
  activeServerId,
  backend,
  systemStats,
  testingServerId,
  onSelectBackend,
  onSelectServer,
  onAddServer,
  onDeleteServer,
  onTestServer,
  onDiagnoseTarget,
  onFreeMemory,
  onExportBackup,
  onImportBackup,
}) => {
  const [name, setName] = useState('');
  const [protocol, setProtocol] = useState<'http' | 'https'>('http');
  const [hostInput, setHostInput] = useState('127.0.0.1');
  const [portInput, setPortInput] = useState('8188');
  const [authType, setAuthType] = useState<ComfyServerProfile['authType']>('none');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [token, setToken] = useState('');

  const [isDiagnosingDraft, setIsDiagnosingDraft] = useState(false);
  const [draftDiagnosis, setDraftDiagnosis] = useState<WorkstationDiagnosis | null>(null);

  const [backupNotice, setBackupNotice] = useState<string | null>(null);
  const [licenseText, setLicenseText] = useState<string>('');
  const [showLicense, setShowLicense] = useState(false);

  useEffect(() => {
    if (!showLicense || licenseText) return;
    fetch('/api/license')
      .then((r) => r.json())
      .then((d) => setLicenseText(d.license || 'GNU General Public License v3.0'))
      .catch(() => setLicenseText('GNU General Public License v3.0'));
  }, [showLicense, licenseText]);

  const handleHostChange = (val: string) => {
    const trimmed = val.trim();
    if (/^https?:\/\//i.test(trimmed)) {
      try {
        const parsed = new URL(trimmed);
        setProtocol(parsed.protocol === 'https:' ? 'https' : 'http');
        setHostInput(parsed.hostname);
        if (parsed.port) {
          setPortInput(parsed.port);
        }
        setDraftDiagnosis(null);
        return;
      } catch {
        // Fall through if partial URL while typing
      }
    }
    setHostInput(val);
    setDraftDiagnosis(null);
  };

  const buildDraftPayload = () => ({
    url: buildTargetUrl(protocol, hostInput, portInput),
    authType,
    username: authType === 'basic' ? username : undefined,
    password: authType === 'basic' ? password : undefined,
    token: authType === 'bearer' || authType === 'apikey' ? token : undefined,
  });

  const handleDiagnoseDraft = async () => {
    const payload = buildDraftPayload();
    if (!payload.url) return;
    setIsDiagnosingDraft(true);
    try {
      const result = await onDiagnoseTarget(payload);
      setDraftDiagnosis(result);
    } finally {
      setIsDiagnosingDraft(false);
    }
  };

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    const cleanUrl = buildTargetUrl(protocol, hostInput, portInput);
    if (!cleanUrl) return;
    const defaultLabel = `${hostInput.trim()}:${portInput.trim() || '8188'}`;
    const newServer: ComfyServerProfile = {
      id: `srv-${Date.now()}`,
      name: name.trim() || `Workstation (${defaultLabel})`,
      url: cleanUrl,
      authType,
      username: authType === 'basic' ? username : undefined,
      password: authType === 'basic' ? password : undefined,
      token: authType === 'bearer' || authType === 'apikey' ? token : undefined,
      autoConnect: true,
      status:
        draftDiagnosis?.outcome === 'connected'
          ? 'connected'
          : draftDiagnosis?.hostReachable
          ? 'host_only'
          : 'unknown',
      lastTestedAt: draftDiagnosis ? Date.now() : undefined,
      version: draftDiagnosis?.stats?.system?.comfyui_version,
      lastDiagnosis: draftDiagnosis ?? undefined,
    };
    onAddServer(newServer, draftDiagnosis);
    setName('');
    setDraftDiagnosis(null);
  };

  const handleImportFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const text = await file.text();
    const res = onImportBackup(text);
    setBackupNotice(res.message);
    e.target.value = '';
  };

  const gpuDevice = systemStats?.devices?.[0];
  const vramUsedGb = gpuDevice
    ? ((gpuDevice.vram_total - gpuDevice.vram_free) / 1024 ** 3).toFixed(1)
    : null;
  const vramTotalGb = gpuDevice ? (gpuDevice.vram_total / 1024 ** 3).toFixed(1) : null;
  const vramPercent = gpuDevice
    ? Math.round(((gpuDevice.vram_total - gpuDevice.vram_free) / Math.max(1, gpuDevice.vram_total)) * 100)
    : 0;

  const ramTotal = systemStats?.system?.ram_total ?? 0;
  const ramFree = systemStats?.system?.ram_free ?? 0;
  const ramPercent = ramTotal ? Math.round(((ramTotal - ramFree) / ramTotal) * 100) : 0;

  return (
    <div className="mx-auto max-w-[1440px] px-4 sm:px-6 py-6 space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-slate-200 dark:border-zinc-800 pb-4">
        <div>
          <h1 className="text-lg font-semibold text-slate-900 dark:text-zinc-100">
            Workstations & Compute Backends
          </h1>
          <p className="text-sm text-slate-500 dark:text-zinc-400">
            Switch between instant Local Dream inference and remote ComfyUI workstations, with two-stage IP ping and port diagnostics.
          </p>
        </div>

        <div className="inline-flex rounded-md border border-slate-200 dark:border-zinc-800 bg-slate-100 dark:bg-zinc-900 p-0.5">
          <button
            type="button"
            onClick={() => onSelectBackend('local')}
            className={`px-3 py-1.5 rounded text-xs font-medium whitespace-nowrap transition-colors ${
              backend === 'local'
                ? 'bg-white dark:bg-zinc-800 text-slate-900 dark:text-zinc-100 shadow-xs'
                : 'text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-zinc-200'
            }`}
          >
            Local Dream Studio
          </button>
          <button
            type="button"
            onClick={() => onSelectBackend('comfyui')}
            className={`px-3 py-1.5 rounded text-xs font-medium whitespace-nowrap transition-colors ${
              backend === 'comfyui'
                ? 'bg-white dark:bg-zinc-800 text-slate-900 dark:text-zinc-100 shadow-xs'
                : 'text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-zinc-200'
            }`}
          >
            ComfyUI Workstation
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Left: Saved Workstations + Add Workstation Form */}
        <div className="lg:col-span-7 space-y-5">
          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-200 dark:border-zinc-800 flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
                <Server className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                Saved Workstations
              </div>
              <span className="text-xs text-slate-500 dark:text-zinc-400 tabular-nums">
                {servers.length} configured
              </span>
            </div>

            <div className="divide-y divide-slate-200 dark:divide-zinc-800">
              {servers.map((srv) => {
                const isActive = srv.id === activeServerId;
                const isTesting = testingServerId === srv.id;
                const statusText =
                  srv.status === 'connected'
                    ? 'Connected'
                    : srv.status === 'host_only'
                    ? 'Host Online · Port Closed'
                    : srv.status === 'unreachable'
                    ? 'Unreachable'
                    : 'Not Tested';

                const statusClass =
                  srv.status === 'connected'
                    ? 'text-emerald-600 dark:text-emerald-400'
                    : srv.status === 'host_only'
                    ? 'text-amber-600 dark:text-amber-400'
                    : srv.status === 'unreachable'
                    ? 'text-rose-600 dark:text-rose-400'
                    : 'text-slate-400 dark:text-zinc-500';

                return (
                  <div key={srv.id} className="p-4 space-y-2.5">
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-sm font-medium text-slate-900 dark:text-zinc-100">
                            {srv.name}
                          </span>
                          <span className={`inline-flex items-center gap-1 text-xs font-medium ${statusClass}`}>
                            {srv.status === 'connected' && <Wifi className="w-3.5 h-3.5" />}
                            {srv.status === 'host_only' && <AlertTriangle className="w-3.5 h-3.5" />}
                            {srv.status === 'unreachable' && <WifiOff className="w-3.5 h-3.5" />}
                            {statusText}
                          </span>
                        </div>
                        <div className="text-xs font-mono text-slate-500 dark:text-zinc-400 mt-0.5 break-all">
                          {srv.url}
                          {srv.authType !== 'none' ? ` · Auth: ${srv.authType}` : ''}
                          {srv.version ? ` · ComfyUI ${srv.version}` : ''}
                        </div>
                      </div>

                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => void onTestServer(srv)}
                          disabled={isTesting}
                          className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 px-2.5 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 disabled:opacity-50 whitespace-nowrap"
                        >
                          <RefreshCw className={`w-3.5 h-3.5 ${isTesting ? 'animate-spin' : ''}`} />
                          {isTesting ? 'Checking...' : 'Ping & Check'}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            onSelectServer(srv.id);
                            onSelectBackend('comfyui');
                          }}
                          className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1.5 text-xs font-medium whitespace-nowrap ${
                            isActive && backend === 'comfyui'
                              ? 'bg-sky-600 text-white'
                              : 'border border-slate-200 dark:border-zinc-700 text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800'
                          }`}
                        >
                          {isActive && backend === 'comfyui' && <Check className="w-3.5 h-3.5" />}
                          {isActive && backend === 'comfyui' ? 'Active' : 'Use'}
                        </button>
                        {servers.length > 1 && (
                          <button
                            type="button"
                            onClick={() => onDeleteServer(srv.id)}
                            className="rounded-md p-1.5 text-slate-400 hover:text-rose-600 dark:text-zinc-500 dark:hover:text-rose-400 hover:bg-slate-50 dark:hover:bg-zinc-800"
                            aria-label="Remove workstation"
                          >
                            <Trash2 className="w-4 h-4" />
                          </button>
                        )}
                      </div>
                    </div>

                    {srv.lastDiagnosis && (
                      <div
                        className={`rounded-md border px-3 py-2 text-xs ${
                          srv.lastDiagnosis.outcome === 'connected'
                            ? 'border-emerald-200 dark:border-emerald-900/50 bg-emerald-50/70 dark:bg-emerald-950/20 text-emerald-800 dark:text-emerald-200'
                            : srv.lastDiagnosis.hostReachable
                            ? 'border-amber-200 dark:border-amber-900/50 bg-amber-50/80 dark:bg-amber-950/25 text-amber-900 dark:text-amber-200'
                            : 'border-rose-200 dark:border-rose-900/50 bg-rose-50/80 dark:bg-rose-950/25 text-rose-800 dark:text-rose-200'
                        }`}
                      >
                        <div className="font-medium">{srv.lastDiagnosis.message}</div>
                        <div className="mt-1 text-[11px] opacity-80 flex flex-wrap items-center gap-2 tabular-nums">
                          <span>
                            1. IP Ping ({srv.lastDiagnosis.resolvedIp ?? srv.lastDiagnosis.host}):{' '}
                            {srv.lastDiagnosis.hostReachable
                              ? `Online${srv.lastDiagnosis.pingLatencyMs !== null ? ` (${srv.lastDiagnosis.pingLatencyMs} ms)` : ''}`
                              : 'No reply'}
                          </span>
                          <span>·</span>
                          <span>
                            2. Port {srv.lastDiagnosis.port}:{' '}
                            {srv.lastDiagnosis.portOpen
                              ? srv.lastDiagnosis.comfyConfigured
                                ? 'ComfyUI Ready'
                                : 'Open (Non-ComfyUI / Auth)'
                              : 'Closed / Refused'}
                          </span>
                        </div>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {/* Add a Workstation Form */}
          <form
            onSubmit={handleCreate}
            className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-4"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
                <Plus className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                Add a Workstation
              </div>
              <span className="text-xs text-slate-500 dark:text-zinc-400">
                Pings IP first, then verifies ComfyUI port
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-12 gap-3">
              <div className="sm:col-span-12">
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Workstation Name
                </label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Living Room RTX 4090"
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs text-slate-900 dark:text-zinc-100"
                />
              </div>

              <div className="sm:col-span-3">
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Protocol
                </label>
                <select
                  value={protocol}
                  onChange={(e) => {
                    setProtocol(e.target.value as 'http' | 'https');
                    setDraftDiagnosis(null);
                  }}
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
                >
                  <option value="http">http://</option>
                  <option value="https">https://</option>
                </select>
              </div>

              <div className="sm:col-span-6">
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Computer IP Address or Hostname
                </label>
                <input
                  type="text"
                  value={hostInput}
                  onChange={(e) => handleHostChange(e.target.value)}
                  placeholder="192.168.1.50 or desktop.local"
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs font-mono text-slate-900 dark:text-zinc-100"
                />
              </div>

              <div className="sm:col-span-3">
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  ComfyUI Port
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  value={portInput}
                  onChange={(e) => {
                    setPortInput(e.target.value);
                    setDraftDiagnosis(null);
                  }}
                  placeholder="8188"
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs font-mono text-slate-900 dark:text-zinc-100 tabular-nums"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Authentication
                </label>
                <select
                  value={authType}
                  onChange={(e) => setAuthType(e.target.value as ComfyServerProfile['authType'])}
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
                >
                  <option value="none">No Authentication</option>
                  <option value="basic">HTTP Basic Auth</option>
                  <option value="bearer">Bearer Token</option>
                  <option value="apikey">API Key Header</option>
                </select>
              </div>
              {(authType === 'bearer' || authType === 'apikey') && (
                <div>
                  <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                    Access Token / Key
                  </label>
                  <input
                    type="password"
                    value={token}
                    onChange={(e) => setToken(e.target.value)}
                    placeholder="Secret token"
                    className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs text-slate-900 dark:text-zinc-100"
                  />
                </div>
              )}
              {authType === 'basic' && (
                <div className="grid grid-cols-2 gap-2">
                  <div>
                    <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                      Username
                    </label>
                    <input
                      type="text"
                      value={username}
                      onChange={(e) => setUsername(e.target.value)}
                      className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                      Password
                    </label>
                    <input
                      type="password"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
                    />
                  </div>
                </div>
              )}
            </div>

            {draftDiagnosis && (
              <div
                className={`rounded-md border p-3 space-y-2 text-xs ${
                  draftDiagnosis.outcome === 'connected'
                    ? 'border-emerald-200 dark:border-emerald-900/60 bg-emerald-50/70 dark:bg-emerald-950/25 text-emerald-900 dark:text-emerald-200'
                    : draftDiagnosis.hostReachable
                    ? 'border-amber-200 dark:border-amber-900/60 bg-amber-50/80 dark:bg-amber-950/25 text-amber-900 dark:text-amber-200'
                    : 'border-rose-200 dark:border-rose-900/60 bg-rose-50/80 dark:bg-rose-950/25 text-rose-900 dark:text-rose-200'
                }`}
              >
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <div className="rounded border border-black/10 dark:border-white/10 bg-white/60 dark:bg-black/20 px-2.5 py-2">
                    <div className="text-[11px] opacity-75">Step 1 · Ping Computer IP</div>
                    <div className="font-medium mt-0.5 flex items-center gap-1.5 tabular-nums">
                      {draftDiagnosis.hostReachable ? (
                        <Check className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                      ) : (
                        <WifiOff className="w-3.5 h-3.5 text-rose-600 dark:text-rose-400 shrink-0" />
                      )}
                      <span>
                        {draftDiagnosis.hostReachable
                          ? `Computer reachable (${draftDiagnosis.resolvedIp ?? draftDiagnosis.host}${
                              draftDiagnosis.pingLatencyMs !== null
                                ? `, ${draftDiagnosis.pingLatencyMs} ms`
                                : ''
                            })`
                          : `No response from ${draftDiagnosis.host}`}
                      </span>
                    </div>
                  </div>
                  <div className="rounded border border-black/10 dark:border-white/10 bg-white/60 dark:bg-black/20 px-2.5 py-2">
                    <div className="text-[11px] opacity-75">
                      Step 2 · Check ComfyUI Port ({draftDiagnosis.port})
                    </div>
                    <div className="font-medium mt-0.5 flex items-center gap-1.5">
                      {draftDiagnosis.comfyConfigured ? (
                        <Check className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                      ) : (
                        <AlertTriangle className="w-3.5 h-3.5 text-amber-600 dark:text-amber-400 shrink-0" />
                      )}
                      <span>
                        {draftDiagnosis.comfyConfigured
                          ? 'ComfyUI API active'
                          : draftDiagnosis.portOpen
                          ? 'Port open, ComfyUI did not verify'
                          : 'Port closed / not listening'}
                      </span>
                    </div>
                  </div>
                </div>
                <p className="font-medium leading-relaxed">{draftDiagnosis.message}</p>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={handleDiagnoseDraft}
                disabled={isDiagnosingDraft || !hostInput.trim()}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 hover:bg-slate-50 dark:hover:bg-zinc-800 disabled:opacity-50 px-3 py-2 text-xs font-medium text-slate-800 dark:text-zinc-200 whitespace-nowrap"
              >
                {isDiagnosingDraft ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Activity className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400" />
                )}
                {isDiagnosingDraft ? 'Pinging & Checking Port...' : 'Ping & Check Port'}
              </button>
              <button
                type="submit"
                disabled={!hostInput.trim()}
                className="inline-flex items-center gap-1.5 rounded-md bg-sky-600 hover:bg-sky-700 disabled:opacity-50 px-4 py-2 text-xs font-medium text-white whitespace-nowrap"
              >
                <Plus className="w-3.5 h-3.5" />
                Add Workstation
              </button>
            </div>
          </form>
        </div>

        {/* Right: Hardware Telemetry + Backup & License */}
        <div className="lg:col-span-5 space-y-5">
          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
                <Cpu className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                Workstation Telemetry
              </div>
              {backend === 'comfyui' && systemStats && (
                <button
                  type="button"
                  onClick={() => void onFreeMemory()}
                  className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 px-2.5 py-1 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap"
                >
                  <HardDrive className="w-3.5 h-3.5" />
                  Free VRAM & Unload Models
                </button>
              )}
            </div>

            {systemStats ? (
              <div className="space-y-3">
                {gpuDevice && (
                  <div className="space-y-1.5">
                    <div className="flex justify-between text-xs">
                      <span className="font-medium text-slate-800 dark:text-zinc-200 truncate">
                        {gpuDevice.name}
                      </span>
                      <span className="text-slate-500 dark:text-zinc-400 tabular-nums shrink-0">
                        {vramUsedGb} / {vramTotalGb} GB VRAM ({vramPercent}%)
                      </span>
                    </div>
                    <div className="h-2 w-full rounded-full bg-slate-100 dark:bg-zinc-800 overflow-hidden">
                      <div
                        className="h-full bg-sky-600 dark:bg-sky-500"
                        style={{ width: `${vramPercent}%` }}
                      />
                    </div>
                  </div>
                )}

                {ramTotal > 0 && (
                  <div className="space-y-1.5">
                    <div className="flex justify-between text-xs">
                      <span className="font-medium text-slate-800 dark:text-zinc-200">
                        System Memory
                      </span>
                      <span className="text-slate-500 dark:text-zinc-400 tabular-nums">
                        {((ramTotal - ramFree) / 1024 ** 3).toFixed(1)} /{' '}
                        {(ramTotal / 1024 ** 3).toFixed(1)} GB ({ramPercent}%)
                      </span>
                    </div>
                    <div className="h-2 w-full rounded-full bg-slate-100 dark:bg-zinc-800 overflow-hidden">
                      <div
                        className="h-full bg-emerald-600 dark:bg-emerald-500"
                        style={{ width: `${ramPercent}%` }}
                      />
                    </div>
                  </div>
                )}

                <div className="text-xs text-slate-500 dark:text-zinc-400 pt-1">
                  OS: {systemStats.system?.os ?? 'Unknown'} · Python{' '}
                  {systemStats.system?.python_version ?? '—'} · PyTorch{' '}
                  {systemStats.system?.pytorch_version ?? '—'}
                </div>
              </div>
            ) : (
              <div className="rounded-md border border-dashed border-slate-200 dark:border-zinc-800 px-4 py-6 text-center text-xs text-slate-500 dark:text-zinc-400">
                Ping and connect to a live ComfyUI workstation to view real-time GPU VRAM, system RAM, and unload controls.
              </div>
            )}
          </div>

          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-3">
            <div className="text-sm font-medium text-slate-900 dark:text-zinc-100">
              Configuration Backup & License
            </div>
            <p className="text-xs text-slate-500 dark:text-zinc-400">
              Export or restore your saved workstations, workflows, and prompt presets as JSON.
            </p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={onExportBackup}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap"
              >
                <Download className="w-3.5 h-3.5" />
                Export JSON
              </button>
              <label className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 cursor-pointer whitespace-nowrap">
                <Upload className="w-3.5 h-3.5" />
                Restore JSON
                <input
                  type="file"
                  accept="application/json,.json"
                  onChange={handleImportFile}
                  className="hidden"
                />
              </label>
              <button
                type="button"
                onClick={() => setShowLicense((v) => !v)}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap"
              >
                <FileText className="w-3.5 h-3.5" />
                {showLicense ? 'Hide GPL-3.0' : 'GPL-3.0 License'}
              </button>
            </div>
            {backupNotice && (
              <div className="text-xs text-sky-700 dark:text-sky-300">{backupNotice}</div>
            )}
            {showLicense && (
              <pre className="max-h-48 overflow-y-auto rounded-md border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-950 p-3 text-[11px] font-mono text-slate-600 dark:text-zinc-400 whitespace-pre-wrap">
                {licenseText || 'Loading license...'}
              </pre>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
