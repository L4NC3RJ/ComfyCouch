import { useEffect, useMemo, useState } from 'react';
import { Sun, Moon, AlertCircle, X } from 'lucide-react';
import {
  DEFAULT_LOCAL_MODELS,
  DEFAULT_PROMPT_PRESETS,
  DEFAULT_SERVERS,
  DEFAULT_WORKFLOWS,
  INITIAL_GALLERY,
} from './data/presets';
import type {
  ComfyObjectSummary,
  ComfyServerProfile,
  ComfySystemStats,
  ExecutionBackend,
  GalleryItem,
  GenerationParams,
  LocalEngineSettings,
  LocalModelProfile,
  PromptPreset,
  QueueJob,
  StudioTab,
  WorkflowTemplate,
} from './types/studio';
import { compileComfyApiWorkflow } from './utils/comfyCompiler';
import {
  runLocalImg2ImgPreview,
  runLocalInpaintComposite,
  runLocalTxt2ImgSynthesis,
  runLocalUpscale,
} from './utils/localCanvasEngine';
import { StudioView } from './components/StudioView';
import { WorkflowsView } from './components/WorkflowsView';
import { GalleryView } from './components/GalleryView';
import { ModelsView } from './components/ModelsView';
import { ServersView } from './components/ServersView';
import { QueueDrawer } from './components/QueueDrawer';

function loadStored<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

export function App() {
  const [darkMode, setDarkMode] = useState<boolean>(() => loadStored('cc_dark_mode', true));
  const [activeTab, setActiveTab] = useState<StudioTab>('studio');
  const [backend, setBackend] = useState<ExecutionBackend>(() => loadStored('cc_backend', 'local'));

  const [servers, setServers] = useState<ComfyServerProfile[]>(() =>
    loadStored('cc_servers', DEFAULT_SERVERS)
  );
  const [activeServerId, setActiveServerId] = useState<string | null>(() =>
    loadStored('cc_active_server_id', DEFAULT_SERVERS[0]?.id ?? null)
  );
  const [systemStats, setSystemStats] = useState<ComfySystemStats | null>(null);
  const [objectSummary, setObjectSummary] = useState<ComfyObjectSummary | null>(null);
  const [isRefreshingRemote, setIsRefreshingRemote] = useState(false);
  const [serverMessage, setServerMessage] = useState<string | null>(null);

  const [workflows, setWorkflows] = useState<WorkflowTemplate[]>(() =>
    loadStored('cc_workflows', DEFAULT_WORKFLOWS)
  );
  const [presets, setPresets] = useState<PromptPreset[]>(() =>
    loadStored('cc_presets', DEFAULT_PROMPT_PRESETS)
  );
  const [models, setModels] = useState<LocalModelProfile[]>(() =>
    loadStored('cc_models', DEFAULT_LOCAL_MODELS)
  );
  const [engineSettings, setEngineSettings] = useState<LocalEngineSettings>(() =>
    loadStored('cc_engine_settings', {
      safetyFilterEnabled: true,
      tileSize: 768,
      precision: 'INT8 NPU',
      keepMediaInMemoryOnly: false,
      autoRetryHttps: true,
    })
  );

  const [gallery, setGallery] = useState<GalleryItem[]>(() => loadStored('cc_gallery', INITIAL_GALLERY));
  const [deletedUndoBuffer, setDeletedUndoBuffer] = useState<GalleryItem[] | null>(null);

  const [queueJobs, setQueueJobs] = useState<QueueJob[]>([]);
  const [queueOpen, setQueueOpen] = useState(false);
  const [errorBanner, setErrorBanner] = useState<{ summary: string; detail?: string } | null>(null);
  const [showErrorDetail, setShowErrorDetail] = useState(false);

  const [params, setParams] = useState<GenerationParams>({
    mode: 'txt2img',
    architecture: 'checkpoint',
    workflowId: DEFAULT_WORKFLOWS[0].id,
    positivePrompt: DEFAULT_PROMPT_PRESETS[0].positive,
    negativePrompt: DEFAULT_PROMPT_PRESETS[0].negative,
    seed: 48291034,
    lockSeed: false,
    steps: 28,
    cfg: 6.5,
    sampler: 'dpmpp_2m',
    scheduler: 'karras',
    width: 1024,
    height: 1024,
    batchSize: 1,
    denoise: 0.65,
    checkpointModel: 'sd_xl_base_1.0.safetensors',
    unetModel: 'flux1-dev-fp8.safetensors',
    vaeModel: 'ae.safetensors',
    clipModel: 't5xxl_fp8_e4m3fn.safetensors',
    upscaleModel: '4x_UltraSharpV2_Lite.pth',
    upscaleFactor: 2,
    sharpenStrength: 0.35,
    videoFrames: 49,
    videoFps: 16,
    loras: [],
    sourceImageUrl: INITIAL_GALLERY[0].imageUrl,
    maskDataUrl: null,
    featherPx: 8,
  });

  const [latestResult, setLatestResult] = useState<GalleryItem | null>(INITIAL_GALLERY[0]);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
    localStorage.setItem('cc_dark_mode', JSON.stringify(darkMode));
  }, [darkMode]);

  useEffect(() => {
    localStorage.setItem('cc_backend', JSON.stringify(backend));
  }, [backend]);

  useEffect(() => {
    localStorage.setItem('cc_servers', JSON.stringify(servers));
  }, [servers]);

  useEffect(() => {
    localStorage.setItem('cc_active_server_id', JSON.stringify(activeServerId));
  }, [activeServerId]);

  useEffect(() => {
    localStorage.setItem('cc_workflows', JSON.stringify(workflows));
  }, [workflows]);

  useEffect(() => {
    localStorage.setItem('cc_presets', JSON.stringify(presets));
  }, [presets]);

  useEffect(() => {
    localStorage.setItem('cc_models', JSON.stringify(models));
  }, [models]);

  useEffect(() => {
    localStorage.setItem('cc_engine_settings', JSON.stringify(engineSettings));
  }, [engineSettings]);

  useEffect(() => {
    if (!engineSettings.keepMediaInMemoryOnly) {
      try {
        localStorage.setItem('cc_gallery', JSON.stringify(gallery.slice(0, 24)));
      } catch {
        // Ignore quota errors for large base64 images
      }
    }
  }, [gallery, engineSettings.keepMediaInMemoryOnly]);

  const activeServer = useMemo(
    () => servers.find((s) => s.id === activeServerId) ?? servers[0] ?? null,
    [servers, activeServerId]
  );

  const activeJobsCount = useMemo(
    () => queueJobs.filter((j) => j.status === 'running' || j.status === 'pending').length,
    [queueJobs]
  );

  const isGenerating = activeJobsCount > 0;

  const parseObjectInfo = (raw: Record<string, { input?: { required?: Record<string, unknown[]> } }>): ComfyObjectSummary => {
    const extract = (nodeName: string, inputName: string): string[] => {
      const list = raw[nodeName]?.input?.required?.[inputName]?.[0];
      return Array.isArray(list) ? list.map(String) : [];
    };
    return {
      checkpoints: extract('CheckpointLoaderSimple', 'ckpt_name'),
      unets: extract('UNETLoader', 'unet_name'),
      vaes: extract('VAELoader', 'vae_name'),
      clips: extract('DualCLIPLoader', 'clip_name1'),
      loras: extract('LoraLoader', 'lora_name'),
      upscalers: extract('UpscaleModelLoader', 'model_name'),
      samplers: extract('KSampler', 'sampler_name'),
      schedulers: extract('KSampler', 'scheduler'),
    };
  };

  const handleTestServer = async (srv: ComfyServerProfile) => {
    setServerMessage(null);
    try {
      const res = await fetch('/api/comfy/stats', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server: srv }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || `HTTP ${res.status}`);
      }
      setSystemStats(data as ComfySystemStats);
      setServers((prev) =>
        prev.map((item) =>
          item.id === srv.id
            ? {
                ...item,
                status: 'connected',
                lastTestedAt: Date.now(),
                version: (data as ComfySystemStats).system?.comfyui_version,
              }
            : item
        )
      );
      setServerMessage(`Connected to ${srv.name} (${srv.url}).`);
      void syncRemoteModels(srv);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Unable to reach ComfyUI server';
      setServers((prev) =>
        prev.map((item) => (item.id === srv.id ? { ...item, status: 'unreachable', lastTestedAt: Date.now() } : item))
      );
      setServerMessage(`Connection failed for ${srv.name}: ${msg}`);
    }
  };

  const syncRemoteModels = async (target?: ComfyServerProfile) => {
    const srv = target ?? activeServer;
    if (!srv) return;
    setIsRefreshingRemote(true);
    try {
      const res = await fetch('/api/comfy/object-info', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server: srv }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
      setObjectSummary(parseObjectInfo(data));
      setServerMessage(`Synced node schemas and models from ${srv.name}.`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Model sync failed';
      setErrorBanner({ summary: 'Failed to sync ComfyUI models', detail: msg });
    } finally {
      setIsRefreshingRemote(false);
    }
  };

  const handleFreeVram = async (srv: ComfyServerProfile) => {
    try {
      const res = await fetch('/api/comfy/free', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server: srv, unloadModels: true, freeMemory: true }),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      setServerMessage(`Requested VRAM release and model unload on ${srv.name}.`);
      await handleTestServer(srv);
    } catch (err) {
      setErrorBanner({
        summary: 'Failed to free server memory',
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const handleGenerate = async (frontOfQueue = false) => {
    const wf = workflows.find((w) => w.id === params.workflowId) ?? workflows[0];
    const usedSeed = params.lockSeed ? params.seed : Math.floor(Math.random() * 999999999);
    if (!params.lockSeed) {
      setParams((prev) => ({ ...prev, seed: usedSeed }));
    }

    const activeParams: GenerationParams = { ...params, seed: usedSeed };
    const jobId = `job-${Date.now()}`;
    const newJob: QueueJob = {
      id: jobId,
      mode: activeParams.mode,
      backend,
      workflowName: wf.name,
      positivePrompt: activeParams.positivePrompt,
      status: 'running',
      progress: 12,
      createdAt: Date.now(),
    };

    setQueueJobs((prev) => [newJob, ...prev]);
    setErrorBanner(null);

    try {
      if (backend === 'comfyui') {
        if (!activeServer) {
          throw new Error('No ComfyUI server configured. Add one in the Servers tab.');
        }

        let uploadedSourceName: string | undefined;
        let uploadedMaskName: string | undefined;

        if (
          (activeParams.mode === 'img2img' || activeParams.mode === 'inpaint' || activeParams.mode === 'upscale') &&
          activeParams.sourceImageUrl
        ) {
          setQueueJobs((prev) => prev.map((j) => (j.id === jobId ? { ...j, progress: 22 } : j)));
          const srcDataUrl = activeParams.sourceImageUrl.startsWith('data:')
            ? activeParams.sourceImageUrl
            : await toDataUrl(activeParams.sourceImageUrl);
          const uploadRes = await fetch('/api/comfy/upload', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              server: activeServer,
              dataUrl: srcDataUrl,
              filename: `comfycouch_src_${Date.now()}.png`,
              overwrite: true,
            }),
          });
          const uploadJson = await uploadRes.json();
          if (!uploadRes.ok) throw new Error(uploadJson.error || 'Failed to upload source image');
          uploadedSourceName = uploadJson.name;
        }

        if (activeParams.mode === 'inpaint' && activeParams.maskDataUrl) {
          const maskRes = await fetch('/api/comfy/upload', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              server: activeServer,
              dataUrl: activeParams.maskDataUrl,
              filename: `comfycouch_mask_${Date.now()}.png`,
              overwrite: true,
            }),
          });
          const maskJson = await maskRes.json();
          if (!maskRes.ok) throw new Error(maskJson.error || 'Failed to upload mask');
          uploadedMaskName = maskJson.name;
        }

        const compiledPrompt = compileComfyApiWorkflow(wf, activeParams, uploadedSourceName, uploadedMaskName);
        setQueueJobs((prev) => prev.map((j) => (j.id === jobId ? { ...j, progress: 35 } : j)));

        const submitRes = await fetch('/api/comfy/prompt', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            server: activeServer,
            prompt: compiledPrompt,
            front: frontOfQueue,
          }),
        });
        const submitData = await submitRes.json();
        if (!submitRes.ok || submitData.error) {
          throw new Error(submitData.error ? JSON.stringify(submitData.error) : `HTTP ${submitRes.status}`);
        }

        const promptId = submitData.prompt_id as string;
        setQueueJobs((prev) => prev.map((j) => (j.id === jobId ? { ...j, promptId, progress: 50 } : j)));

        // Poll /history/{prompt_id}
        let outputUrl: string | null = null;
        for (let attempt = 0; attempt < 45; attempt++) {
          await new Promise((r) => setTimeout(r, 1200));
          const histRes = await fetch('/api/comfy/history', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ server: activeServer, promptId }),
          });
          if (!histRes.ok) continue;
          const histJson = (await histRes.json()) as Record<string, { outputs?: Record<string, { images?: Array<{ filename: string; subfolder: string; type: string }> }> }>;
          const entry = histJson[promptId];
          if (entry?.outputs) {
            for (const out of Object.values(entry.outputs)) {
              const firstImg = out.images?.[0];
              if (firstImg) {
                const viewRes = await fetch('/api/comfy/view', {
                  method: 'POST',
                  headers: { 'Content-Type': 'application/json' },
                  body: JSON.stringify({
                    server: activeServer,
                    filename: firstImg.filename,
                    subfolder: firstImg.subfolder,
                    type: firstImg.type,
                  }),
                });
                const viewData = await viewRes.json();
                if (viewRes.ok && viewData.dataUrl) {
                  outputUrl = viewData.dataUrl;
                  break;
                }
              }
            }
          }
          if (outputUrl) break;
          setQueueJobs((prev) =>
            prev.map((j) => (j.id === jobId ? { ...j, progress: Math.min(92, 50 + attempt * 2) } : j))
          );
        }

        if (!outputUrl) {
          throw new Error('Job submitted to ComfyUI queue, timed out waiting for output image.');
        }

        const created: GalleryItem = {
          id: `gal-${Date.now()}`,
          imageUrl: outputUrl,
          mode: activeParams.mode,
          backend: 'comfyui',
          prompt: activeParams.positivePrompt,
          negativePrompt: activeParams.negativePrompt,
          model:
            activeParams.mode === 'upscale'
              ? activeParams.upscaleModel
              : activeParams.architecture === 'checkpoint'
              ? activeParams.checkpointModel
              : activeParams.unetModel,
          seed: usedSeed,
          steps: activeParams.steps,
          cfg: activeParams.cfg,
          sampler: activeParams.sampler,
          scheduler: activeParams.scheduler,
          width: activeParams.width,
          height: activeParams.height,
          createdAt: Date.now(),
          workflowName: wf.name,
        };

        setGallery((prev) => [created, ...prev]);
        setLatestResult(created);
        setQueueJobs((prev) =>
          prev.map((j) => (j.id === jobId ? { ...j, status: 'completed', progress: 100, resultUrl: outputUrl! } : j))
        );
      } else {
        // Local Studio Execution (In-Browser Canvas Engine)
        await new Promise((r) => setTimeout(r, 220));
        setQueueJobs((prev) => prev.map((j) => (j.id === jobId ? { ...j, progress: 55 } : j)));

        let dataUrl = '';
        let outW = activeParams.width;
        let outH = activeParams.height;

        if (activeParams.mode === 'upscale') {
          if (!activeParams.sourceImageUrl) {
            throw new Error('Select or upload a source image before upscaling.');
          }
          const upscaled = await runLocalUpscale(
            activeParams.sourceImageUrl,
            activeParams.upscaleFactor,
            activeParams.sharpenStrength
          );
          dataUrl = upscaled.dataUrl;
          outW = upscaled.width;
          outH = upscaled.height;
        } else if (activeParams.mode === 'img2img') {
          if (!activeParams.sourceImageUrl) {
            throw new Error('Select or upload a source image for Img2Img.');
          }
          const res = await runLocalImg2ImgPreview(
            activeParams.sourceImageUrl,
            activeParams.denoise,
            activeParams.positivePrompt,
            activeParams.width,
            activeParams.height
          );
          dataUrl = res.dataUrl;
          outW = res.width;
          outH = res.height;
        } else if (activeParams.mode === 'inpaint') {
          if (!activeParams.sourceImageUrl) {
            throw new Error('Load a base image into the Inpainting Canvas first.');
          }
          if (!activeParams.maskDataUrl) {
            throw new Error('Paint a mask over the region you want to inpaint.');
          }
          const res = await runLocalInpaintComposite(
            activeParams.sourceImageUrl,
            activeParams.maskDataUrl,
            activeParams.denoise,
            activeParams.positivePrompt
          );
          dataUrl = res.dataUrl;
          outW = res.width;
          outH = res.height;
        } else {
          dataUrl = runLocalTxt2ImgSynthesis(
            activeParams.positivePrompt,
            usedSeed,
            activeParams.width,
            activeParams.height
          );
        }

        const created: GalleryItem = {
          id: `gal-${Date.now()}`,
          imageUrl: dataUrl,
          mode: activeParams.mode,
          backend: 'local',
          prompt: activeParams.positivePrompt,
          negativePrompt: activeParams.negativePrompt,
          model:
            activeParams.mode === 'upscale'
              ? activeParams.upscaleModel
              : activeParams.architecture === 'checkpoint'
              ? activeParams.checkpointModel
              : activeParams.unetModel,
          seed: usedSeed,
          steps: activeParams.steps,
          cfg: activeParams.cfg,
          sampler: activeParams.sampler,
          scheduler: activeParams.scheduler,
          width: outW,
          height: outH,
          createdAt: Date.now(),
          workflowName: wf.name,
        };

        setGallery((prev) => [created, ...prev]);
        setLatestResult(created);
        setQueueJobs((prev) =>
          prev.map((j) => (j.id === jobId ? { ...j, status: 'completed', progress: 100, resultUrl: dataUrl } : j))
        );
      }
    } catch (err) {
      const detail = err instanceof Error ? err.message : String(err);
      setQueueJobs((prev) =>
        prev.map((j) => (j.id === jobId ? { ...j, status: 'failed', error: detail } : j))
      );
      setErrorBanner({
        summary: backend === 'comfyui' ? 'ComfyUI execution failed' : 'Local Studio processing failed',
        detail,
      });
    }
  };

  const handleExportBackup = () => {
    const sanitizedServers = servers.map(({ password: _p, token: _t, ...rest }) => rest);
    const backup = {
      exportedAt: new Date().toISOString(),
      servers: sanitizedServers,
      workflows,
      presets,
      models,
      engineSettings,
    };
    const blob = new Blob([JSON.stringify(backup, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `comfycouch-backup-${Date.now()}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleImportBackup = (raw: string) => {
    try {
      const parsed = JSON.parse(raw) as Partial<{
        servers: ComfyServerProfile[];
        workflows: WorkflowTemplate[];
        presets: PromptPreset[];
        models: LocalModelProfile[];
        engineSettings: LocalEngineSettings;
      }>;
      if (Array.isArray(parsed.servers)) setServers(parsed.servers);
      if (Array.isArray(parsed.workflows)) setWorkflows(parsed.workflows);
      if (Array.isArray(parsed.presets)) setPresets(parsed.presets);
      if (Array.isArray(parsed.models)) setModels(parsed.models);
      if (parsed.engineSettings) setEngineSettings(parsed.engineSettings);
      setServerMessage('Configuration restored from backup. Re-enter server passwords or tokens if required.');
    } catch {
      setErrorBanner({ summary: 'Invalid backup JSON file' });
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100">
      {/* Strictly 3-zone Top Navigation Bar */}
      <header className="border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900">
        <div className="max-w-[1400px] mx-auto px-6 h-14 flex items-center justify-between gap-8">
          {/* Zone 1: Single text brand wordmark */}
          <button
            type="button"
            onClick={() => setActiveTab('studio')}
            className="font-display text-lg font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0"
          >
            ComfyCouch
          </button>

          {/* Zone 2: 5 concise single-line nav links */}
          <nav className="flex items-center gap-6 overflow-x-auto">
            {(
              [
                { id: 'studio', label: 'Studio' },
                { id: 'workflows', label: 'Workflows' },
                { id: 'gallery', label: 'Gallery' },
                { id: 'models', label: 'Models' },
                { id: 'servers', label: 'Servers' },
              ] as const
            ).map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`text-sm font-medium transition-colors whitespace-nowrap shrink-0 py-1 border-b-2 ${
                  activeTab === item.id
                    ? 'text-slate-900 dark:text-white border-indigo-600'
                    : 'text-slate-600 dark:text-slate-400 border-transparent hover:text-slate-900 dark:hover:text-slate-100'
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          {/* Zone 3: Single primary action button */}
          <div className="shrink-0">
            <button
              type="button"
              onClick={() => setQueueOpen(true)}
              className="px-4 py-2 text-xs font-semibold rounded-lg bg-indigo-600 text-white hover:bg-indigo-500 transition-colors whitespace-nowrap shrink-0 font-mono tabular-nums"
            >
              Queue ({activeJobsCount})
            </button>
          </div>
        </div>
      </header>

      {/* Main Workspace */}
      <main className="flex-1 max-w-[1400px] w-full mx-auto px-6 py-5 space-y-5">
        {/* Workspace Control Bar (Execution Target + Theme Switch) */}
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-4 py-2.5">
          <div className="flex flex-wrap items-center gap-3">
            <span className="text-xs font-medium text-slate-500 dark:text-slate-400">Execution Backend</span>
            <div className="flex items-center gap-1 p-0.5 rounded-lg bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <button
                type="button"
                onClick={() => setBackend('local')}
                className={`px-3 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  backend === 'local'
                    ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 shadow-xs'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                Local Studio (In-Browser)
              </button>
              <button
                type="button"
                onClick={() => setBackend('comfyui')}
                className={`px-3 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  backend === 'comfyui'
                    ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 shadow-xs'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                ComfyUI Server
              </button>
            </div>

            {backend === 'comfyui' && (
              <div className="flex items-center gap-2">
                <select
                  value={activeServer?.id ?? ''}
                  onChange={(e) => setActiveServerId(e.target.value)}
                  className="rounded-md border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-2.5 py-1 text-xs"
                >
                  {servers.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name} ({s.status ?? 'untested'})
                    </option>
                  ))}
                </select>
                <button
                  type="button"
                  onClick={() => setActiveTab('servers')}
                  className="text-xs text-indigo-600 dark:text-indigo-400 hover:underline whitespace-nowrap"
                >
                  Configure
                </button>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => setDarkMode((d) => !d)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
          >
            {darkMode ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
            {darkMode ? 'Light' : 'Dark'}
          </button>
        </div>

        {/* ComfyChair Error Banner with Expandable Detail */}
        {errorBanner && (
          <div className="rounded-xl border border-rose-500/40 bg-rose-50 dark:bg-rose-950/30 px-4 py-3 text-xs text-rose-700 dark:text-rose-200 space-y-2">
            <div className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <AlertCircle className="w-4 h-4 shrink-0" />
                <span className="font-medium">{errorBanner.summary}</span>
              </div>
              <div className="flex items-center gap-2 shrink-0">
                {errorBanner.detail && (
                  <button
                    type="button"
                    onClick={() => setShowErrorDetail((v) => !v)}
                    className="underline font-medium"
                  >
                    {showErrorDetail ? 'Hide' : 'Show'}
                  </button>
                )}
                <button type="button" onClick={() => setErrorBanner(null)}>
                  <X className="w-4 h-4" />
                </button>
              </div>
            </div>
            {showErrorDetail && errorBanner.detail && (
              <pre className="p-2.5 rounded bg-rose-950/40 text-rose-100 font-mono text-[11px] overflow-x-auto">
                {errorBanner.detail}
              </pre>
            )}
          </div>
        )}

        {/* Active View */}
        {activeTab === 'studio' && (
          <StudioView
            params={params}
            onChange={setParams}
            workflows={workflows}
            presets={presets}
            onSavePreset={(name) => {
              const newPreset: PromptPreset = {
                id: `preset-${Date.now()}`,
                name,
                positive: params.positivePrompt,
                negative: params.negativePrompt,
                tags: [params.mode, params.architecture],
                favorite: false,
              };
              setPresets((prev) => [newPreset, ...prev]);
            }}
            onApplyPreset={(preset) =>
              setParams((prev) => ({
                ...prev,
                positivePrompt: preset.positive,
                negativePrompt: preset.negative,
              }))
            }
            gallery={gallery}
            backend={backend}
            objectSummary={objectSummary}
            latestResult={latestResult}
            isGenerating={isGenerating}
            generationStatusText={
              backend === 'comfyui'
                ? 'Running workflow on ComfyUI server...'
                : 'Processing on Local Studio canvas...'
            }
            onGenerate={(front) => void handleGenerate(front)}
            onNavigateTab={setActiveTab}
          />
        )}

        {activeTab === 'workflows' && (
          <WorkflowsView
            workflows={workflows}
            onSaveWorkflow={(wf) =>
              setWorkflows((prev) => {
                const exists = prev.some((x) => x.id === wf.id);
                return exists ? prev.map((x) => (x.id === wf.id ? wf : x)) : [wf, ...prev];
              })
            }
            onDeleteWorkflow={(id) => setWorkflows((prev) => prev.filter((w) => w.id !== id))}
            onUseInStudio={(wf) => {
              setParams((prev) => ({
                ...prev,
                mode: wf.mode,
                architecture: wf.architecture,
                workflowId: wf.id,
              }));
              setActiveTab('studio');
            }}
          />
        )}

        {activeTab === 'gallery' && (
          <GalleryView
            items={gallery}
            onDeleteItems={(ids) => {
              const removed = gallery.filter((i) => ids.includes(i.id));
              setDeletedUndoBuffer(removed);
              setGallery((prev) => prev.filter((i) => !ids.includes(i.id)));
            }}
            onUndoDelete={() => {
              if (!deletedUndoBuffer) return;
              setGallery((prev) => [...deletedUndoBuffer, ...prev]);
              setDeletedUndoBuffer(null);
            }}
            canUndoDelete={Boolean(deletedUndoBuffer && deletedUndoBuffer.length > 0)}
            onSendToStudio={(item, targetMode) => {
              const matchingWf = workflows.find((w) => w.mode === targetMode && w.enabledInStudio);
              setParams((prev) => ({
                ...prev,
                mode: targetMode,
                workflowId: matchingWf ? matchingWf.id : prev.workflowId,
                sourceImageUrl: item.imageUrl,
                maskDataUrl: null,
                positivePrompt: item.prompt || prev.positivePrompt,
                negativePrompt: item.negativePrompt || prev.negativePrompt,
              }));
              setActiveTab('studio');
            }}
          />
        )}

        {activeTab === 'models' && (
          <ModelsView
            models={models}
            onAddModel={(m) => setModels((prev) => [m, ...prev])}
            onDeleteModel={(id) => setModels((prev) => prev.filter((m) => m.id !== id))}
            engineSettings={engineSettings}
            onUpdateSettings={(patch) => setEngineSettings((prev) => ({ ...prev, ...patch }))}
            objectSummary={objectSummary}
            onRefreshRemoteModels={() => void syncRemoteModels()}
            isRefreshingRemote={isRefreshingRemote}
          />
        )}

        {activeTab === 'servers' && (
          <ServersView
            servers={servers}
            activeServerId={activeServerId}
            onSelectServer={(id) => {
              setActiveServerId(id);
              setBackend('comfyui');
            }}
            onAddServer={(srv) => {
              setServers((prev) => [...prev, srv]);
              setActiveServerId(srv.id);
            }}
            onDeleteServer={(id) => setServers((prev) => prev.filter((s) => s.id !== id))}
            onTestServer={handleTestServer}
            onFreeVram={handleFreeVram}
            systemStats={systemStats}
            serverMessage={serverMessage}
            onExportBackup={handleExportBackup}
            onImportBackup={handleImportBackup}
          />
        )}
      </main>

      <QueueDrawer
        open={queueOpen}
        onClose={() => setQueueOpen(false)}
        jobs={queueJobs}
        backend={backend}
        onCancelJob={(id) =>
          setQueueJobs((prev) => prev.map((j) => (j.id === id ? { ...j, status: 'cancelled' } : j)))
        }
        onClearCompleted={() =>
          setQueueJobs((prev) => prev.filter((j) => j.status === 'running' || j.status === 'pending'))
        }
        onInterruptServer={async () => {
          if (!activeServer) return;
          await fetch('/api/comfy/queue-action', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ server: activeServer, action: 'interrupt' }),
          });
        }}
        onRefreshRemoteQueue={async () => {
          if (!activeServer) return;
          await fetch('/api/comfy/queue', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ server: activeServer }),
          });
        }}
      />
    </div>
  );
}

async function toDataUrl(url: string): Promise<string> {
  const res = await fetch(url);
  const blob = await res.blob();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}

export default App;
