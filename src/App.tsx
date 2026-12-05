import { useEffect, useMemo, useState } from 'react';
import { Sun, Moon, ListOrdered } from 'lucide-react';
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
  WorkstationDiagnosis,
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

const STORAGE_KEY = 'comfycouch_studio_state_v2';

const DEFAULT_PARAMS: GenerationParams = {
  mode: 'txt2img',
  architecture: 'checkpoint',
  workflowId: 'wf-sdxl-txt2img',
  positivePrompt:
    'minimalist architectural concrete atrium with warm morning light streaming across a travertine bench, indoor olive tree, 35mm lens, editorial photography',
  negativePrompt: 'blurry, lowres, watermark, oversaturated, distorted geometry',
  seed: 48291034,
  lockSeed: false,
  steps: 24,
  cfg: 6.5,
  sampler: 'dpmpp_2m',
  scheduler: 'karras',
  width: 1024,
  height: 1024,
  batchSize: 1,
  denoise: 0.68,
  checkpointModel: 'sd_xl_base_1.0.safetensors',
  unetModel: 'flux1-dev-fp8.safetensors',
  vaeModel: 'ae.safetensors',
  clipModel: 't5xxl_fp8_e4m3fn.safetensors',
  upscaleModel: '4x_UltraSharpV2_Lite.pth',
  upscaleFactor: 2,
  sharpenStrength: 0.45,
  videoFrames: 49,
  videoFps: 16,
  loras: [],
  sourceImageUrl: null,
  maskDataUrl: null,
  featherPx: 8,
};

const DEFAULT_ENGINE_SETTINGS: LocalEngineSettings = {
  safetyFilterEnabled: true,
  tileSize: 768,
  precision: 'W8A16',
  keepMediaInMemoryOnly: false,
  autoRetryHttps: true,
};

interface PersistedState {
  servers?: ComfyServerProfile[];
  activeServerId?: string;
  backend?: ExecutionBackend;
  workflows?: WorkflowTemplate[];
  presets?: PromptPreset[];
  localModels?: LocalModelProfile[];
  engineSettings?: LocalEngineSettings;
  gallery?: GalleryItem[];
  darkMode?: boolean;
}

function loadInitialState(): PersistedState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? (JSON.parse(raw) as PersistedState) : {};
  } catch {
    return {};
  }
}

export function App() {
  const initial = useMemo(() => loadInitialState(), []);

  const [darkMode, setDarkMode] = useState<boolean>(initial.darkMode ?? true);
  const [activeTab, setActiveTab] = useState<StudioTab>('studio');
  const [queueOpen, setQueueOpen] = useState(false);

  const [servers, setServers] = useState<ComfyServerProfile[]>(
    initial.servers?.length ? initial.servers : DEFAULT_SERVERS
  );
  const [activeServerId, setActiveServerId] = useState<string>(
    initial.activeServerId ?? DEFAULT_SERVERS[0].id
  );
  const [backend, setBackend] = useState<ExecutionBackend>(initial.backend ?? 'local');
  const [testingServerId, setTestingServerId] = useState<string | null>(null);
  const [systemStats, setSystemStats] = useState<ComfySystemStats | null>(null);
  const [objectSummary, setObjectSummary] = useState<ComfyObjectSummary | null>(null);

  const [workflows, setWorkflows] = useState<WorkflowTemplate[]>(
    initial.workflows?.length ? initial.workflows : DEFAULT_WORKFLOWS
  );
  const [presets, setPresets] = useState<PromptPreset[]>(
    initial.presets?.length ? initial.presets : DEFAULT_PROMPT_PRESETS
  );
  const [localModels, setLocalModels] = useState<LocalModelProfile[]>(
    initial.localModels?.length ? initial.localModels : DEFAULT_LOCAL_MODELS
  );
  const [engineSettings, setEngineSettings] = useState<LocalEngineSettings>(
    initial.engineSettings ?? DEFAULT_ENGINE_SETTINGS
  );

  const [gallery, setGallery] = useState<GalleryItem[]>(
    initial.gallery?.length ? initial.gallery : INITIAL_GALLERY
  );
  const [deletedHistory, setDeletedHistory] = useState<GalleryItem[]>([]);
  const [params, setParams] = useState<GenerationParams>(DEFAULT_PARAMS);

  const [jobs, setJobs] = useState<QueueJob[]>([]);
  const [isGenerating, setIsGenerating] = useState(false);
  const [generationStatusText, setGenerationStatusText] = useState('');

  const activeServer = useMemo(
    () => servers.find((s) => s.id === activeServerId) ?? servers[0],
    [servers, activeServerId]
  );

  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) root.classList.add('dark');
    else root.classList.remove('dark');
  }, [darkMode]);

  useEffect(() => {
    try {
      const payload: PersistedState = {
        servers,
        activeServerId,
        backend,
        workflows,
        presets,
        localModels,
        engineSettings,
        gallery: engineSettings.keepMediaInMemoryOnly
          ? gallery.filter((g) => !g.imageUrl.startsWith('data:'))
          : gallery.slice(0, 40),
        darkMode,
      };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Ignore storage quota overflow
    }
  }, [
    servers,
    activeServerId,
    backend,
    workflows,
    presets,
    localModels,
    engineSettings,
    gallery,
    darkMode,
  ]);

  const syncRemoteModels = async (server: ComfyServerProfile) => {
    try {
      const res = await fetch('/api/comfy/object-info', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server }),
      });
      if (!res.ok) return;
      const summary = (await res.json()) as ComfyObjectSummary;
      setObjectSummary(summary);
    } catch {
      // Ignore object info failures
    }
  };

  const diagnoseTarget = async (
    target: Pick<ComfyServerProfile, 'url' | 'authType' | 'username' | 'password' | 'token'>
  ): Promise<WorkstationDiagnosis> => {
    try {
      const res = await fetch('/api/comfy/diagnose', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server: target }),
      });
      const data = (await res.json()) as WorkstationDiagnosis;
      return data;
    } catch {
      return {
        host: target.url,
        resolvedIp: null,
        port: 8188,
        hostReachable: false,
        pingLatencyMs: null,
        pingMethod: 'none',
        portOpen: false,
        comfyConfigured: false,
        outcome: 'host_unreachable',
        message: 'Could not reach diagnostic proxy to test this workstation.',
      };
    }
  };

  const applyDiagnosisToServer = (server: ComfyServerProfile, diag: WorkstationDiagnosis) => {
    const mappedStatus: ComfyServerProfile['status'] =
      diag.outcome === 'connected'
        ? 'connected'
        : diag.outcome === 'host_only_port_closed' ||
          diag.outcome === 'port_open_not_comfyui' ||
          diag.outcome === 'auth_failed'
        ? 'host_only'
        : 'unreachable';

    setServers((prev) =>
      prev.map((s) =>
        s.id === server.id
          ? {
              ...s,
              status: mappedStatus,
              lastTestedAt: Date.now(),
              version: diag.stats?.system?.comfyui_version,
              lastDiagnosis: diag,
            }
          : s
      )
    );

    if (diag.outcome === 'connected' && diag.stats) {
      setSystemStats(diag.stats);
      void syncRemoteModels(server);
    } else if (server.id === activeServerId) {
      setSystemStats(null);
    }
  };

  const handleTestServer = async (server: ComfyServerProfile) => {
    setTestingServerId(server.id);
    try {
      const diag = await diagnoseTarget(server);
      applyDiagnosisToServer(server, diag);
    } finally {
      setTestingServerId(null);
    }
  };

  const handleFreeMemory = async () => {
    if (!activeServer) return;
    await fetch('/api/comfy/free', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ server: activeServer, unloadModels: true, freeMemory: true }),
    });
    await handleTestServer(activeServer);
  };

  const handleSyncComfyQueue = async () => {
    if (!activeServer) return;
    try {
      const res = await fetch('/api/comfy/queue', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ server: activeServer }),
      });
      if (!res.ok) return;
      const data = (await res.json()) as {
        queue_running?: Array<[number, string]>;
        queue_pending?: Array<[number, string]>;
      };
      const running = (data.queue_running ?? []).map((item) => ({
        id: `comfy-${item[1]}`,
        promptId: item[1],
        mode: 'txt2img' as const,
        backend: 'comfyui' as const,
        workflowName: 'Remote ComfyUI Job',
        positivePrompt: `Prompt ID ${item[1]}`,
        status: 'running' as const,
        progress: 50,
        createdAt: Date.now(),
      }));
      const pending = (data.queue_pending ?? []).map((item) => ({
        id: `comfy-${item[1]}`,
        promptId: item[1],
        mode: 'txt2img' as const,
        backend: 'comfyui' as const,
        workflowName: 'Remote ComfyUI Job',
        positivePrompt: `Prompt ID ${item[1]}`,
        status: 'pending' as const,
        progress: 0,
        createdAt: Date.now(),
      }));
      if (running.length > 0 || pending.length > 0) {
        setJobs((prev) => {
          const done = prev.filter((j) => j.status !== 'running' && j.status !== 'pending');
          return [...running, ...pending, ...done];
        });
      }
    } catch {
      // Ignore queue sync errors
    }
  };

  const handleInterruptComfy = async () => {
    if (!activeServer) return;
    await fetch('/api/comfy/queue-action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ server: activeServer, action: 'interrupt' }),
    });
  };

  const handleGenerate = async (frontOfQueue = false) => {
    const activeWorkflow =
      workflows.find((w) => w.id === params.workflowId) ??
      workflows.find((w) => w.mode === params.mode && w.enabledInStudio) ??
      workflows[0];
    if (!activeWorkflow) return;

    const effectiveSeed = params.lockSeed
      ? params.seed
      : Math.floor(Math.random() * 2_000_000_000);
    const effectiveParams: GenerationParams = { ...params, seed: effectiveSeed };
    if (!params.lockSeed) {
      setParams((prev) => ({ ...prev, seed: effectiveSeed }));
    }

    const jobId = `job-${Date.now()}`;
    const startTime = Date.now();
    const newJob: QueueJob = {
      id: jobId,
      mode: effectiveParams.mode,
      backend,
      workflowName: activeWorkflow.name,
      positivePrompt: effectiveParams.positivePrompt,
      status: 'running',
      progress: 8,
      currentStep: 1,
      totalSteps: effectiveParams.steps,
      createdAt: startTime,
    };

    setJobs((prev) => (frontOfQueue ? [newJob, ...prev] : [newJob, ...prev]));
    setIsGenerating(true);

    if (backend === 'local') {
      setGenerationStatusText(`Synthesizing locally (${engineSettings.precision})...`);
      const totalTicks = 8;
      for (let i = 1; i <= totalTicks; i++) {
        await new Promise((r) => setTimeout(r, 95));
        const pct = Math.round((i / totalTicks) * 92);
        const step = Math.max(1, Math.round((i / totalTicks) * effectiveParams.steps));
        setJobs((prev) =>
          prev.map((j) => (j.id === jobId ? { ...j, progress: pct, currentStep: step } : j))
        );
      }

      try {
        let resultDataUrl = '';
        let outWidth = effectiveParams.width;
        let outHeight = effectiveParams.height;

        if (effectiveParams.mode === 'upscale' && effectiveParams.sourceImageUrl) {
          const upscaled = await runLocalUpscale(
            effectiveParams.sourceImageUrl,
            effectiveParams.upscaleFactor,
            effectiveParams.sharpenStrength
          );
          resultDataUrl = upscaled.dataUrl;
          outWidth = upscaled.width;
          outHeight = upscaled.height;
        } else if (
          effectiveParams.mode === 'inpaint' &&
          effectiveParams.sourceImageUrl &&
          effectiveParams.maskDataUrl
        ) {
          const inpainted = await runLocalInpaintComposite(
            effectiveParams.sourceImageUrl,
            effectiveParams.maskDataUrl,
            effectiveParams.denoise,
            effectiveParams.positivePrompt
          );
          resultDataUrl = inpainted.dataUrl;
          outWidth = inpainted.width;
          outHeight = inpainted.height;
        } else if (effectiveParams.mode === 'img2img' && effectiveParams.sourceImageUrl) {
          const transformed = await runLocalImg2ImgPreview(
            effectiveParams.sourceImageUrl,
            effectiveParams.denoise,
            effectiveParams.positivePrompt,
            effectiveParams.width,
            effectiveParams.height
          );
          resultDataUrl = transformed.dataUrl;
          outWidth = transformed.width;
          outHeight = transformed.height;
        } else {
          resultDataUrl = runLocalTxt2ImgSynthesis(
            effectiveParams.positivePrompt,
            effectiveSeed,
            effectiveParams.width,
            effectiveParams.height
          );
        }

        const item: GalleryItem = {
          id: `gal-${Date.now()}`,
          imageUrl: resultDataUrl,
          mode: effectiveParams.mode,
          backend: 'local',
          prompt:
            effectiveParams.mode === 'upscale'
              ? `Upscaled ${effectiveParams.upscaleFactor}x via ${effectiveParams.upscaleModel}`
              : effectiveParams.positivePrompt,
          negativePrompt: effectiveParams.negativePrompt,
          model:
            effectiveParams.mode === 'upscale'
              ? effectiveParams.upscaleModel
              : effectiveParams.architecture === 'unet'
              ? effectiveParams.unetModel
              : effectiveParams.checkpointModel,
          seed: effectiveSeed,
          steps: effectiveParams.steps,
          cfg: effectiveParams.cfg,
          sampler: effectiveParams.sampler,
          scheduler: effectiveParams.scheduler,
          width: outWidth,
          height: outHeight,
          createdAt: Date.now(),
          workflowName: activeWorkflow.name,
        };
        setGallery((prev) => [item, ...prev]);
        setJobs((prev) =>
          prev.map((j) =>
            j.id === jobId
              ? {
                  ...j,
                  status: 'completed',
                  progress: 100,
                  currentStep: effectiveParams.steps,
                  elapsedMs: Date.now() - startTime,
                  resultUrl: resultDataUrl,
                }
              : j
          )
        );
      } catch (err) {
        setJobs((prev) =>
          prev.map((j) =>
            j.id === jobId
              ? {
                  ...j,
                  status: 'failed',
                  error: err instanceof Error ? err.message : 'Local synthesis failed',
                }
              : j
          )
        );
      } finally {
        setIsGenerating(false);
        setGenerationStatusText('');
      }
      return;
    }

    // Remote ComfyUI Execution via Express proxy
    try {
      setGenerationStatusText(`Dispatching to ${activeServer.name}...`);
      const runtimeParams = { ...effectiveParams };

      if (effectiveParams.sourceImageUrl) {
        const uploadRes = await fetch('/api/comfy/upload', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            server: activeServer,
            dataUrl: effectiveParams.sourceImageUrl,
            filename: `comfycouch_src_${Date.now()}.png`,
          }),
        });
        if (uploadRes.ok) {
          const uploaded = (await uploadRes.json()) as { name?: string };
          if (uploaded.name) runtimeParams.sourceImageUrl = uploaded.name;
        }
      }

      if (effectiveParams.maskDataUrl && effectiveParams.mode === 'inpaint') {
        const maskRes = await fetch('/api/comfy/upload', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            server: activeServer,
            dataUrl: effectiveParams.maskDataUrl,
            filename: `comfycouch_mask_${Date.now()}.png`,
          }),
        });
        if (maskRes.ok) {
          const uploaded = (await maskRes.json()) as { name?: string };
          if (uploaded.name) runtimeParams.maskDataUrl = uploaded.name;
        }
      }

      const compiledPrompt = compileComfyApiWorkflow(activeWorkflow, runtimeParams);
      const submitRes = await fetch('/api/comfy/prompt', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          server: activeServer,
          prompt: compiledPrompt,
          front: frontOfQueue,
        }),
      });

      if (!submitRes.ok) {
        const errPayload = (await submitRes.json()) as { error?: string };
        throw new Error(errPayload.error || 'Failed to queue prompt on ComfyUI server');
      }

      const submitData = (await submitRes.json()) as { prompt_id: string };
      const promptId = submitData.prompt_id;

      setGenerationStatusText('Sampling on remote GPU...');
      let outputUrl: string | null = null;
      for (let attempt = 0; attempt < 90; attempt++) {
        await new Promise((r) => setTimeout(r, 1200));
        setJobs((prev) =>
          prev.map((j) =>
            j.id === jobId ? { ...j, promptId, progress: Math.min(92, 15 + attempt * 2) } : j
          )
        );
        const histRes = await fetch('/api/comfy/history', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ server: activeServer, promptId }),
        });
        if (!histRes.ok) continue;
        const histData = (await histRes.json()) as Record<
          string,
          {
            outputs?: Record<
              string,
              { images?: Array<{ filename: string; subfolder: string; type: string }> }
            >;
          }
        >;
        const record = histData[promptId];
        if (record?.outputs) {
          for (const nodeOut of Object.values(record.outputs)) {
            const firstImg = nodeOut.images?.[0];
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
              if (viewRes.ok) {
                const viewJson = (await viewRes.json()) as { dataUrl?: string };
                outputUrl = viewJson.dataUrl ?? null;
                break;
              }
            }
          }
          if (outputUrl) break;
        }
      }

      if (!outputUrl) {
        throw new Error('Timed out waiting for ComfyUI output image');
      }

      const item: GalleryItem = {
        id: `gal-${Date.now()}`,
        imageUrl: outputUrl,
        mode: effectiveParams.mode,
        backend: 'comfyui',
        prompt: effectiveParams.positivePrompt,
        negativePrompt: effectiveParams.negativePrompt,
        model:
          effectiveParams.architecture === 'unet'
            ? effectiveParams.unetModel
            : effectiveParams.checkpointModel,
        seed: effectiveSeed,
        steps: effectiveParams.steps,
        cfg: effectiveParams.cfg,
        sampler: effectiveParams.sampler,
        scheduler: effectiveParams.scheduler,
        width: effectiveParams.width,
        height: effectiveParams.height,
        createdAt: Date.now(),
        workflowName: activeWorkflow.name,
      };

      setGallery((prev) => [item, ...prev]);
      setJobs((prev) =>
        prev.map((j) =>
          j.id === jobId
            ? {
                ...j,
                status: 'completed',
                progress: 100,
                elapsedMs: Date.now() - startTime,
                resultUrl: outputUrl ?? undefined,
              }
            : j
        )
      );
    } catch (err) {
      setJobs((prev) =>
        prev.map((j) =>
          j.id === jobId
            ? {
                ...j,
                status: 'failed',
                error: err instanceof Error ? err.message : 'ComfyUI execution failed',
              }
            : j
        )
      );
    } finally {
      setIsGenerating(false);
      setGenerationStatusText('');
    }
  };

  const activeQueueCount = jobs.filter(
    (j) => j.status === 'running' || j.status === 'pending'
  ).length;

  const navTabs: Array<{ id: StudioTab; label: string }> = [
    { id: 'studio', label: 'Studio' },
    { id: 'workflows', label: 'Workflows' },
    { id: 'gallery', label: 'Gallery' },
    { id: 'models', label: 'Models' },
    { id: 'servers', label: 'Workstations' },
  ];

  return (
    <div className="min-h-screen bg-slate-50 dark:bg-zinc-950 text-slate-900 dark:text-zinc-100 flex flex-col">
      {/* Strictly 3-Zone Top Bar */}
      <header className="sticky top-0 z-40 h-14 border-b border-slate-200 dark:border-zinc-800 bg-white/95 dark:bg-zinc-950/95 backdrop-blur-sm">
        <div className="mx-auto max-w-[1440px] h-full px-4 sm:px-6 flex items-center justify-between gap-4">
          {/* Left: Brand Wordmark */}
          <button
            type="button"
            onClick={() => setActiveTab('studio')}
            className="flex items-center gap-2 font-semibold text-base tracking-tight text-slate-900 dark:text-zinc-100 whitespace-nowrap shrink-0"
          >
            <span className="h-2.5 w-2.5 rounded-sm bg-sky-600 dark:bg-sky-500" />
            ComfyCouch
          </button>

          {/* Center: 5 Primary Tabs */}
          <nav className="flex items-center gap-1 overflow-x-auto">
            {navTabs.map((tab) => {
              const active = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setActiveTab(tab.id)}
                  className={`px-3 py-1.5 rounded-md text-xs font-medium whitespace-nowrap shrink-0 transition-colors ${
                    active
                      ? 'bg-slate-900 text-white dark:bg-zinc-100 dark:text-zinc-900'
                      : 'text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-zinc-100 hover:bg-slate-100 dark:hover:bg-zinc-900'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </nav>

          {/* Right: Queue Trigger + Theme Toggle */}
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setQueueOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap tabular-nums"
            >
              <ListOrdered className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400" />
              Queue ({activeQueueCount})
            </button>
            <button
              type="button"
              onClick={() => setDarkMode((d) => !d)}
              className="rounded-md border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-1.5 text-slate-600 dark:text-zinc-300 hover:bg-slate-50 dark:hover:bg-zinc-800"
              aria-label="Toggle color theme"
            >
              {darkMode ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>
          </div>
        </div>
      </header>

      <main className="flex-1">
        {activeTab === 'studio' && (
          <StudioView
            params={params}
            onChange={setParams}
            workflows={workflows}
            presets={presets}
            onSavePreset={(presetName) => {
              setPresets((prev) => [
                {
                  id: `preset-${Date.now()}`,
                  name: presetName,
                  positive: params.positivePrompt,
                  negative: params.negativePrompt,
                  tags: [params.mode],
                  favorite: true,
                },
                ...prev,
              ]);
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
            latestResult={gallery[0] ?? null}
            isGenerating={isGenerating}
            generationStatusText={generationStatusText}
            onGenerate={handleGenerate}
            onNavigateTab={(t) => setActiveTab(t)}
          />
        )}

        {activeTab === 'workflows' && (
          <WorkflowsView
            workflows={workflows}
            onSaveWorkflow={(wf) =>
              setWorkflows((prev) => {
                const exists = prev.some((w) => w.id === wf.id);
                return exists ? prev.map((w) => (w.id === wf.id ? wf : w)) : [wf, ...prev];
              })
            }
            onDeleteWorkflow={(id) =>
              setWorkflows((prev) => prev.filter((w) => w.id !== id))
            }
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
              const removed = gallery.filter((g) => ids.includes(g.id));
              setDeletedHistory((prev) => [...removed, ...prev]);
              setGallery((prev) => prev.filter((g) => !ids.includes(g.id)));
            }}
            onUndoDelete={() => {
              if (deletedHistory.length === 0) return;
              setGallery((prev) => [...deletedHistory, ...prev]);
              setDeletedHistory([]);
            }}
            canUndoDelete={deletedHistory.length > 0}
            onSendToStudio={(item, targetMode) => {
              const matchingWf = workflows.find(
                (w) => w.mode === targetMode && w.enabledInStudio
              );
              setParams((prev) => ({
                ...prev,
                mode: targetMode,
                workflowId: matchingWf?.id ?? prev.workflowId,
                sourceImageUrl: item.imageUrl,
                maskDataUrl: null,
              }));
              setActiveTab('studio');
            }}
          />
        )}

        {activeTab === 'models' && (
          <ModelsView
            localModels={localModels}
            onAddLocalModel={(model) => setLocalModels((prev) => [model, ...prev])}
            onToggleModelInstalled={(id) =>
              setLocalModels((prev) =>
                prev.map((m) => (m.id === id ? { ...m, installed: !m.installed } : m))
              )
            }
            objectSummary={objectSummary}
            engineSettings={engineSettings}
            onUpdateSettings={setEngineSettings}
          />
        )}

        {activeTab === 'servers' && (
          <ServersView
            servers={servers}
            activeServerId={activeServerId}
            backend={backend}
            systemStats={systemStats}
            testingServerId={testingServerId}
            onSelectBackend={setBackend}
            onSelectServer={setActiveServerId}
            onAddServer={(srv, initialDiagnosis) => {
              setServers((prev) => [...prev, srv]);
              setActiveServerId(srv.id);
              if (initialDiagnosis) {
                applyDiagnosisToServer(srv, initialDiagnosis);
              } else {
                void handleTestServer(srv);
              }
            }}
            onDeleteServer={(id) => {
              setServers((prev) => {
                const next = prev.filter((s) => s.id !== id);
                if (activeServerId === id && next[0]) {
                  setActiveServerId(next[0].id);
                }
                return next;
              });
            }}
            onTestServer={handleTestServer}
            onDiagnoseTarget={diagnoseTarget}
            onFreeMemory={handleFreeMemory}
            onExportBackup={() => {
              const data = JSON.stringify(
                { servers, workflows, presets, localModels, engineSettings },
                null,
                2
              );
              const blob = new Blob([data], { type: 'application/json' });
              const url = URL.createObjectURL(blob);
              const a = document.createElement('a');
              a.href = url;
              a.download = `comfycouch-backup-${new Date().toISOString().slice(0, 10)}.json`;
              a.click();
              URL.revokeObjectURL(url);
            }}
            onImportBackup={(jsonText) => {
              try {
                const parsed = JSON.parse(jsonText) as PersistedState;
                if (parsed.servers?.length) setServers(parsed.servers);
                if (parsed.workflows?.length) setWorkflows(parsed.workflows);
                if (parsed.presets?.length) setPresets(parsed.presets);
                if (parsed.localModels?.length) setLocalModels(parsed.localModels);
                if (parsed.engineSettings) setEngineSettings(parsed.engineSettings);
                return { ok: true, message: 'Backup configuration restored cleanly.' };
              } catch {
                return { ok: false, message: 'Invalid backup JSON file.' };
              }
            }}
          />
        )}
      </main>

      <QueueDrawer
        isOpen={queueOpen}
        onClose={() => setQueueOpen(false)}
        jobs={jobs}
        backend={backend}
        onCancelJob={(id) =>
          setJobs((prev) =>
            prev.map((j) => (j.id === id ? { ...j, status: 'cancelled', progress: 0 } : j))
          )
        }
        onClearCompleted={() =>
          setJobs((prev) => prev.filter((j) => j.status === 'running' || j.status === 'pending'))
        }
        onSyncComfyQueue={handleSyncComfyQueue}
        onInterruptComfy={handleInterruptComfy}
      />
    </div>
  );
}

export default App;
