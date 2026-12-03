import React, { useMemo, useState } from 'react';
import {
  Play,
  Shuffle,
  Lock,
  Unlock,
  Layers,
  Plus,
  Trash2,
  Code2,
  Download,
  Upload,
  Image as ImageIcon,
  SlidersHorizontal,
  ArrowRight,
  Check,
} from 'lucide-react';
import { ASPECT_PRESETS, SAMPLER_OPTIONS, SCHEDULER_OPTIONS } from '../data/presets';
import { compileComfyApiWorkflow, snapToVideoFrameGrid } from '../utils/comfyCompiler';
import type {
  ComfyObjectSummary,
  ExecutionBackend,
  GalleryItem,
  GenerationMode,
  GenerationParams,
  LoRAChainItem,
  PromptPreset,
  WorkflowTemplate,
} from '../types/studio';
import { InpaintCanvas } from './InpaintCanvas';
import { PromptEditor } from './PromptEditor';

interface StudioViewProps {
  params: GenerationParams;
  onChange: (updater: (prev: GenerationParams) => GenerationParams) => void;
  workflows: WorkflowTemplate[];
  presets: PromptPreset[];
  onSavePreset: (name: string) => void;
  onApplyPreset: (preset: PromptPreset) => void;
  gallery: GalleryItem[];
  backend: ExecutionBackend;
  objectSummary: ComfyObjectSummary | null;
  latestResult: GalleryItem | null;
  isGenerating: boolean;
  generationStatusText: string;
  onGenerate: (frontOfQueue?: boolean) => void;
  onNavigateTab: (tab: 'gallery' | 'servers' | 'workflows') => void;
}

const MODES: Array<{ id: GenerationMode; label: string }> = [
  { id: 'txt2img', label: 'Txt2Img' },
  { id: 'img2img', label: 'Img2Img' },
  { id: 'inpaint', label: 'Inpaint' },
  { id: 'upscale', label: 'Upscale' },
  { id: 'txt2vid', label: 'Txt2Vid' },
];

export const StudioView: React.FC<StudioViewProps> = ({
  params,
  onChange,
  workflows,
  presets,
  onSavePreset,
  onApplyPreset,
  gallery,
  backend,
  objectSummary,
  latestResult,
  isGenerating,
  generationStatusText,
  onGenerate,
  onNavigateTab,
}) => {
  const [showJsonModal, setShowJsonModal] = useState(false);
  const [showGalleryPicker, setShowGalleryPicker] = useState(false);
  const [compareBeforeAfter, setCompareBeforeAfter] = useState(false);
  const [copiedJson, setCopiedJson] = useState(false);

  const matchingWorkflows = useMemo(
    () => workflows.filter((w) => w.enabledInStudio && w.mode === params.mode),
    [workflows, params.mode]
  );

  const activeWorkflow = useMemo(
    () =>
      workflows.find((w) => w.id === params.workflowId) ??
      matchingWorkflows[0] ??
      workflows[0],
    [workflows, matchingWorkflows, params.workflowId]
  );

  const compiledJson = useMemo(
    () => JSON.stringify(compileComfyApiWorkflow(activeWorkflow, params), null, 2),
    [activeWorkflow, params]
  );

  const checkpointOptions = objectSummary?.checkpoints.length
    ? objectSummary.checkpoints
    : ['sd_xl_base_1.0.safetensors', 'juggernautXL_v9Rdphoto2.safetensors', 'dreamshaper_8.safetensors'];

  const unetOptions = objectSummary?.unets.length
    ? objectSummary.unets
    : ['flux1-dev-fp8.safetensors', 'z_image_turbo_bf16.safetensors', 'wan2.2_t2v_14B_fp8.safetensors'];

  const loraOptions = objectSummary?.loras.length
    ? objectSummary.loras
    : ['add_more_details.safetensors', 'film_grain_xl.safetensors', 'wan2.2_turbo_lora.safetensors'];

  const upscalerOptions = objectSummary?.upscalers.length
    ? objectSummary.upscalers
    : ['4x_UltraSharpV2_Lite.pth', 'RealESRGAN_x4plus_anime_6B.pth', 'RealESRGAN_x4plus.pth'];

  const samplerList = objectSummary?.samplers.length ? objectSummary.samplers : SAMPLER_OPTIONS;
  const schedulerList = objectSummary?.schedulers.length ? objectSummary.schedulers : SCHEDULER_OPTIONS;

  const handleModeSwitch = (mode: GenerationMode) => {
    const firstMatch = workflows.find((w) => w.enabledInStudio && w.mode === mode);
    onChange((prev) => ({
      ...prev,
      mode,
      workflowId: firstMatch ? firstMatch.id : prev.workflowId,
      architecture: firstMatch ? firstMatch.architecture : prev.architecture,
      sourceImageUrl:
        (mode === 'img2img' || mode === 'inpaint' || mode === 'upscale') && !prev.sourceImageUrl && gallery[0]
          ? gallery[0].imageUrl
          : prev.sourceImageUrl,
    }));
  };

  const handleSourceUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        const resultStr = reader.result;
        onChange((prev) => ({ ...prev, sourceImageUrl: resultStr, maskDataUrl: null }));
      }
    };
    reader.readAsDataURL(file);
  };

  const addLora = () => {
    if (params.loras.length >= 5) return;
    const nextItem: LoRAChainItem = {
      id: `lora-${Date.now()}`,
      name: loraOptions[0],
      strengthModel: 0.75,
      strengthClip: 0.75,
      enabled: true,
    };
    onChange((prev) => ({ ...prev, loras: [...prev.loras, nextItem] }));
  };

  const updateLora = (id: string, patch: Partial<LoRAChainItem>) => {
    onChange((prev) => ({
      ...prev,
      loras: prev.loras.map((item) => (item.id === id ? { ...item, ...patch } : item)),
    }));
  };

  const removeLora = (id: string) => {
    onChange((prev) => ({
      ...prev,
      loras: prev.loras.filter((item) => item.id !== id),
    }));
  };

  const copyWorkflowJson = async () => {
    await navigator.clipboard.writeText(compiledJson);
    setCopiedJson(true);
    setTimeout(() => setCopiedJson(false), 1800);
  };

  return (
    <div className="space-y-5">
      {/* Generation Mode & Workflow Row */}
      <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-slate-200 dark:border-slate-800">
        <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
          {MODES.map((m) => (
            <button
              key={m.id}
              type="button"
              onClick={() => handleModeSwitch(m.id)}
              className={`px-3.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                params.mode === m.id
                  ? 'bg-indigo-600 text-white shadow-xs'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100'
              }`}
            >
              {m.label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
            <span className="whitespace-nowrap">Workflow</span>
            <select
              value={activeWorkflow?.id ?? ''}
              onChange={(e) => {
                const chosen = workflows.find((w) => w.id === e.target.value);
                onChange((prev) => ({
                  ...prev,
                  workflowId: e.target.value,
                  architecture: chosen ? chosen.architecture : prev.architecture,
                }));
              }}
              className="rounded-md border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100 max-w-[240px]"
            >
              {(matchingWorkflows.length > 0 ? matchingWorkflows : workflows).map((wf) => (
                <option key={wf.id} value={wf.id}>
                  {wf.name}
                </option>
              ))}
            </select>
          </label>

          <button
            type="button"
            onClick={() => setShowJsonModal(true)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
          >
            <Code2 className="w-3.5 h-3.5" />
            API JSON
          </button>
        </div>
      </div>

      {/* Main 2-column Studio Workbench */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left: Preview / Canvas + Prompt Dock */}
        <div className="lg:col-span-7 space-y-5">
          {/* Interactive Viewport */}
          <div className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-xs text-slate-500 dark:text-slate-400 flex items-center gap-2">
                <span className="font-semibold text-slate-800 dark:text-slate-200">
                  {params.mode === 'inpaint'
                    ? 'Inpainting Canvas'
                    : params.mode === 'img2img'
                    ? 'Img2Img Source & Output'
                    : params.mode === 'upscale'
                    ? 'Neural & Local Upscaler'
                    : 'Generation Preview'}
                </span>
                <span aria-hidden="true">·</span>
                <span className="font-mono tabular-nums">
                  {params.width}×{params.height}
                </span>
                {backend === 'local' && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>Local Studio Mode</span>
                  </>
                )}
              </div>

              <div className="flex items-center gap-2">
                {(params.mode === 'img2img' || params.mode === 'inpaint' || params.mode === 'upscale') &&
                  params.sourceImageUrl &&
                  latestResult && (
                    <button
                      type="button"
                      onClick={() => setCompareBeforeAfter((v) => !v)}
                      className={`px-2.5 py-1 text-xs font-medium rounded-md border transition-colors whitespace-nowrap shrink-0 ${
                        compareBeforeAfter
                          ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                          : 'border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300'
                      }`}
                    >
                      {compareBeforeAfter ? 'Showing Output' : 'Compare Output'}
                    </button>
                  )}

                {latestResult && (
                  <button
                    type="button"
                    onClick={() => onNavigateTab('gallery')}
                    className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 dark:text-indigo-400 hover:underline whitespace-nowrap shrink-0"
                  >
                    View in Gallery
                    <ArrowRight className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
            </div>

            {params.mode === 'inpaint' && !compareBeforeAfter ? (
              <InpaintCanvas
                sourceImageUrl={params.sourceImageUrl}
                maskDataUrl={params.maskDataUrl}
                onSourceChange={(url) => onChange((prev) => ({ ...prev, sourceImageUrl: url }))}
                onMaskChange={(mask) => onChange((prev) => ({ ...prev, maskDataUrl: mask }))}
                onOpenGalleryPicker={() => setShowGalleryPicker(true)}
              />
            ) : params.mode === 'img2img' || params.mode === 'upscale' ? (
              <div className="space-y-3">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-2.5 flex flex-col justify-between min-h-[280px]">
                    <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400 mb-2">
                      <span>Source Input</span>
                      <div className="flex items-center gap-2">
                        <label className="cursor-pointer text-indigo-600 dark:text-indigo-400 hover:underline">
                          Upload
                          <input type="file" accept="image/*" onChange={handleSourceUpload} className="hidden" />
                        </label>
                        <button
                          type="button"
                          onClick={() => setShowGalleryPicker(true)}
                          className="text-indigo-600 dark:text-indigo-400 hover:underline"
                        >
                          Gallery
                        </button>
                      </div>
                    </div>
                    {params.sourceImageUrl ? (
                      <img
                        src={params.sourceImageUrl}
                        alt="Source input"
                        referrerPolicy="no-referrer"
                        className="w-full h-60 object-contain rounded"
                      />
                    ) : (
                      <div className="flex-1 flex flex-col items-center justify-center text-xs text-slate-400 gap-2">
                        <Upload className="w-5 h-5" />
                        <span>Choose a source image</span>
                      </div>
                    )}
                  </div>

                  <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-2.5 flex flex-col justify-between min-h-[280px]">
                    <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400 mb-2">
                      <span>Processed Result</span>
                      {latestResult && (
                        <span className="font-mono tabular-nums">
                          {latestResult.width}×{latestResult.height}
                        </span>
                      )}
                    </div>
                    {latestResult ? (
                      <img
                        src={latestResult.imageUrl}
                        alt="Generated result"
                        referrerPolicy="no-referrer"
                        className="w-full h-60 object-contain rounded"
                      />
                    ) : (
                      <div className="flex-1 flex flex-col items-center justify-center text-xs text-slate-400 gap-2 text-center px-4">
                        <ImageIcon className="w-5 h-5" />
                        <span>
                          {params.mode === 'upscale'
                            ? 'Run Upscale to sharpen and enlarge in-browser or via ComfyUI'
                            : 'Run Img2Img to transform the source image'}
                        </span>
                      </div>
                    )}
                  </div>
                </div>
              </div>
            ) : (
              <div className="relative rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 min-h-[340px] flex items-center justify-center overflow-hidden">
                {latestResult ? (
                  <img
                    src={latestResult.imageUrl}
                    alt={latestResult.prompt}
                    referrerPolicy="no-referrer"
                    className="max-h-[460px] w-full object-contain"
                  />
                ) : (
                  <div className="text-center p-8 max-w-md space-y-2">
                    <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                      Ready to generate with {activeWorkflow?.name}
                    </p>
                    <p className="text-xs text-slate-500 dark:text-slate-400">
                      Enter a prompt below or select a preset. Connect a remote ComfyUI instance in Servers for full GPU rendering, or preview locally right now.
                    </p>
                  </div>
                )}

                {isGenerating && (
                  <div className="absolute inset-0 bg-slate-950/70 backdrop-blur-xs flex flex-col items-center justify-center gap-2 text-white p-4">
                    <div className="w-8 h-8 border-2 border-indigo-400 border-t-transparent rounded-full animate-spin" />
                    <p className="text-sm font-medium">{generationStatusText || 'Running workflow...'}</p>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Prompt Editor (hidden only when pure Upscale mode) */}
          {params.mode !== 'upscale' && (
            <div className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4">
              <PromptEditor
                positivePrompt={params.positivePrompt}
                negativePrompt={params.negativePrompt}
                onPositiveChange={(val) => onChange((prev) => ({ ...prev, positivePrompt: val }))}
                onNegativeChange={(val) => onChange((prev) => ({ ...prev, negativePrompt: val }))}
                presets={presets}
                onSavePreset={onSavePreset}
                onApplyPreset={onApplyPreset}
              />
            </div>
          )}
        </div>

        {/* Right: ComfyChair & Local Dream Parameter Inspector */}
        <div className="lg:col-span-5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-5">
          {/* Primary Generate CTA */}
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={isGenerating}
              onClick={() => onGenerate(false)}
              className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-2.5 text-sm font-semibold rounded-lg bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50 transition-colors whitespace-nowrap"
            >
              <Play className="w-4 h-4 fill-current" />
              {isGenerating
                ? 'Running...'
                : params.mode === 'upscale'
                ? `Upscale ${params.upscaleFactor}x`
                : 'Generate'}
            </button>
            {backend === 'comfyui' && (
              <button
                type="button"
                disabled={isGenerating}
                onClick={() => onGenerate(true)}
                title="Add to front of ComfyUI queue"
                className="px-3 py-2.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
              >
                Queue Front
              </button>
            )}
          </div>

          {/* Architecture & Model Selection */}
          {params.mode === 'upscale' ? (
            <div className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-xs font-medium text-slate-700 dark:text-slate-300">Upscale Model</label>
                <select
                  value={params.upscaleModel}
                  onChange={(e) => onChange((prev) => ({ ...prev, upscaleModel: e.target.value }))}
                  className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
                >
                  {upscalerOptions.map((m) => (
                    <option key={m} value={m}>
                      {m}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <span className="text-xs font-medium text-slate-700 dark:text-slate-300 block">Scale Factor</span>
                <div className="grid grid-cols-2 gap-2">
                  {([2, 4] as const).map((factor) => (
                    <button
                      key={factor}
                      type="button"
                      onClick={() => onChange((prev) => ({ ...prev, upscaleFactor: factor }))}
                      className={`py-2 text-xs font-semibold rounded-lg border transition-colors ${
                        params.upscaleFactor === factor
                          ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                          : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400'
                      }`}
                    >
                      {factor}× Resolution
                    </button>
                  ))}
                </div>
              </div>

              <label className="block space-y-1.5">
                <div className="flex justify-between text-xs">
                  <span className="font-medium text-slate-700 dark:text-slate-300">Crisp Edge Sharpening</span>
                  <span className="font-mono tabular-nums text-slate-500">
                    {Math.round(params.sharpenStrength * 100)}%
                  </span>
                </div>
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  value={params.sharpenStrength}
                  onChange={(e) => onChange((prev) => ({ ...prev, sharpenStrength: Number(e.target.value) }))}
                  className="w-full accent-indigo-600"
                />
              </label>
            </div>
          ) : (
            <>
              <div className="space-y-2.5 pt-1 border-t border-slate-100 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-slate-700 dark:text-slate-300 flex items-center gap-1.5">
                    <SlidersHorizontal className="w-3.5 h-3.5" />
                    Model Architecture
                  </span>
                  <div className="flex items-center gap-1 p-0.5 rounded-md bg-slate-100 dark:bg-slate-800">
                    {(['checkpoint', 'unet'] as const).map((arch) => (
                      <button
                        key={arch}
                        type="button"
                        onClick={() => onChange((prev) => ({ ...prev, architecture: arch }))}
                        className={`px-2.5 py-1 text-[11px] font-medium rounded transition-colors ${
                          params.architecture === arch
                            ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 shadow-xs'
                            : 'text-slate-500 dark:text-slate-400'
                        }`}
                      >
                        {arch === 'checkpoint' ? 'Checkpoint' : 'UNET / Flux'}
                      </button>
                    ))}
                  </div>
                </div>

                {params.architecture === 'checkpoint' ? (
                  <select
                    value={params.checkpointModel}
                    onChange={(e) => onChange((prev) => ({ ...prev, checkpointModel: e.target.value }))}
                    className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
                  >
                    {checkpointOptions.map((ckpt) => (
                      <option key={ckpt} value={ckpt}>
                        {ckpt}
                      </option>
                    ))}
                  </select>
                ) : (
                  <div className="space-y-2">
                    <select
                      value={params.unetModel}
                      onChange={(e) => onChange((prev) => ({ ...prev, unetModel: e.target.value }))}
                      className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
                    >
                      {unetOptions.map((u) => (
                        <option key={u} value={u}>
                          {u}
                        </option>
                      ))}
                    </select>
                    <input
                      type="text"
                      value={params.vaeModel}
                      onChange={(e) => onChange((prev) => ({ ...prev, vaeModel: e.target.value }))}
                      placeholder="VAE filename (e.g. ae.safetensors)"
                      className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-1.5 text-xs text-slate-900 dark:text-slate-100 font-mono"
                    />
                  </div>
                )}
              </div>

              {/* Dimensions */}
              <div className="space-y-2 pt-3 border-t border-slate-100 dark:border-slate-800">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-medium text-slate-700 dark:text-slate-300">Dimensions</span>
                  <span className="font-mono tabular-nums text-slate-500">
                    {params.width} × {params.height}
                  </span>
                </div>
                <div className="grid grid-cols-3 gap-1.5">
                  {ASPECT_PRESETS.map((preset) => (
                    <button
                      key={preset.label}
                      type="button"
                      onClick={() => onChange((prev) => ({ ...prev, width: preset.width, height: preset.height }))}
                      className={`px-2 py-1.5 text-[11px] font-medium rounded-md border transition-colors whitespace-nowrap truncate ${
                        params.width === preset.width && params.height === preset.height
                          ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                          : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 hover:bg-slate-50 dark:hover:bg-slate-800'
                      }`}
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>
              </div>

              {/* Sampling & Seed */}
              <div className="grid grid-cols-2 gap-3 pt-3 border-t border-slate-100 dark:border-slate-800">
                <label className="space-y-1">
                  <span className="text-xs font-medium text-slate-700 dark:text-slate-300">Sampler</span>
                  <select
                    value={params.sampler}
                    onChange={(e) => onChange((prev) => ({ ...prev, sampler: e.target.value }))}
                    className="w-full rounded-md border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
                  >
                    {samplerList.map((s) => (
                      <option key={s} value={s}>
                        {s}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="space-y-1">
                  <span className="text-xs font-medium text-slate-700 dark:text-slate-300">Scheduler</span>
                  <select
                    value={params.scheduler}
                    onChange={(e) => onChange((prev) => ({ ...prev, scheduler: e.target.value }))}
                    className="w-full rounded-md border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
                  >
                    {schedulerList.map((s) => (
                      <option key={s} value={s}>
                        {s}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="space-y-1">
                  <div className="flex justify-between text-xs">
                    <span className="font-medium text-slate-700 dark:text-slate-300">Steps</span>
                    <span className="font-mono tabular-nums text-slate-500">{params.steps}</span>
                  </div>
                  <input
                    type="range"
                    min={1}
                    max={60}
                    value={params.steps}
                    onChange={(e) => onChange((prev) => ({ ...prev, steps: Number(e.target.value) }))}
                    className="w-full accent-indigo-600"
                  />
                </label>

                <label className="space-y-1">
                  <div className="flex justify-between text-xs">
                    <span className="font-medium text-slate-700 dark:text-slate-300">CFG Scale</span>
                    <span className="font-mono tabular-nums text-slate-500">{params.cfg.toFixed(1)}</span>
                  </div>
                  <input
                    type="range"
                    min={1}
                    max={20}
                    step={0.5}
                    value={params.cfg}
                    onChange={(e) => onChange((prev) => ({ ...prev, cfg: Number(e.target.value) }))}
                    className="w-full accent-indigo-600"
                  />
                </label>
              </div>

              {(params.mode === 'img2img' || params.mode === 'inpaint') && (
                <label className="block space-y-1 pt-2">
                  <div className="flex justify-between text-xs">
                    <span className="font-medium text-slate-700 dark:text-slate-300">Denoise Strength</span>
                    <span className="font-mono tabular-nums text-slate-500">{params.denoise.toFixed(2)}</span>
                  </div>
                  <input
                    type="range"
                    min={0.05}
                    max={1}
                    step={0.05}
                    value={params.denoise}
                    onChange={(e) => onChange((prev) => ({ ...prev, denoise: Number(e.target.value) }))}
                    className="w-full accent-indigo-600"
                  />
                </label>
              )}

              {params.mode === 'txt2vid' && (
                <div className="grid grid-cols-2 gap-3 pt-2 border-t border-slate-100 dark:border-slate-800">
                  <label className="space-y-1">
                    <div className="flex justify-between text-xs">
                      <span className="font-medium text-slate-700 dark:text-slate-300">Frames (4n+1)</span>
                      <span className="font-mono tabular-nums text-slate-500">{params.videoFrames}</span>
                    </div>
                    <input
                      type="range"
                      min={9}
                      max={121}
                      step={4}
                      value={params.videoFrames}
                      onChange={(e) =>
                        onChange((prev) => ({
                          ...prev,
                          videoFrames: snapToVideoFrameGrid(Number(e.target.value), 4),
                        }))
                      }
                      className="w-full accent-indigo-600"
                    />
                  </label>
                  <label className="space-y-1">
                    <div className="flex justify-between text-xs">
                      <span className="font-medium text-slate-700 dark:text-slate-300">FPS</span>
                      <span className="font-mono tabular-nums text-slate-500">{params.videoFps}</span>
                    </div>
                    <input
                      type="range"
                      min={8}
                      max={30}
                      step={1}
                      value={params.videoFps}
                      onChange={(e) => onChange((prev) => ({ ...prev, videoFps: Number(e.target.value) }))}
                      className="w-full accent-indigo-600"
                    />
                  </label>
                </div>
              )}

              {/* Seed Control */}
              <div className="flex items-center gap-2 pt-3 border-t border-slate-100 dark:border-slate-800">
                <label className="flex-1 flex items-center gap-2">
                  <span className="text-xs font-medium text-slate-700 dark:text-slate-300">Seed</span>
                  <input
                    type="number"
                    value={params.seed}
                    onChange={(e) => onChange((prev) => ({ ...prev, seed: Number(e.target.value) || 0 }))}
                    className="w-full rounded-md border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-2.5 py-1.5 text-xs font-mono tabular-nums text-slate-900 dark:text-slate-100"
                  />
                </label>
                <button
                  type="button"
                  onClick={() =>
                    onChange((prev) => ({ ...prev, seed: Math.floor(Math.random() * 999999999) }))
                  }
                  title="Randomize seed"
                  className="p-2 rounded-md border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <Shuffle className="w-3.5 h-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => onChange((prev) => ({ ...prev, lockSeed: !prev.lockSeed }))}
                  title={params.lockSeed ? 'Seed locked' : 'Seed auto-randomizes'}
                  className={`p-2 rounded-md border ${
                    params.lockSeed
                      ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                      : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300'
                  }`}
                >
                  {params.lockSeed ? <Lock className="w-3.5 h-3.5" /> : <Unlock className="w-3.5 h-3.5" />}
                </button>
              </div>

              {/* ComfyChair LoRA Chain (up to 5 LoRAs) */}
              <div className="space-y-2.5 pt-3 border-t border-slate-100 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-slate-700 dark:text-slate-300 flex items-center gap-1.5">
                    <Layers className="w-3.5 h-3.5" />
                    LoRA Chain ({params.loras.length}/5)
                  </span>
                  <button
                    type="button"
                    disabled={params.loras.length >= 5}
                    onClick={addLora}
                    className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 dark:text-indigo-400 hover:underline disabled:opacity-40"
                  >
                    <Plus className="w-3.5 h-3.5" />
                    Add LoRA
                  </button>
                </div>

                {params.loras.length === 0 ? (
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    No LoRAs chained. Added LoRAs are dynamically wired into your ComfyUI graph.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {params.loras.map((lora) => (
                      <div
                        key={lora.id}
                        className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-2.5 space-y-2"
                      >
                        <div className="flex items-center gap-2">
                          <input
                            type="checkbox"
                            checked={lora.enabled}
                            onChange={(e) => updateLora(lora.id, { enabled: e.target.checked })}
                            className="accent-indigo-600"
                          />
                          <select
                            value={lora.name}
                            onChange={(e) => updateLora(lora.id, { name: e.target.value })}
                            className="flex-1 rounded border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2 py-1 text-xs text-slate-900 dark:text-slate-100"
                          >
                            {loraOptions.map((opt) => (
                              <option key={opt} value={opt}>
                                {opt}
                              </option>
                            ))}
                          </select>
                          <button
                            type="button"
                            onClick={() => removeLora(lora.id)}
                            className="text-slate-400 hover:text-rose-500"
                            title="Remove LoRA"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                        <div className="grid grid-cols-2 gap-2 text-[11px] text-slate-500 dark:text-slate-400">
                          <label className="space-y-0.5">
                            <div className="flex justify-between">
                              <span>Model</span>
                              <span className="font-mono tabular-nums">{lora.strengthModel.toFixed(2)}</span>
                            </div>
                            <input
                              type="range"
                              min={-2}
                              max={2}
                              step={0.05}
                              value={lora.strengthModel}
                              onChange={(e) => updateLora(lora.id, { strengthModel: Number(e.target.value) })}
                              className="w-full accent-indigo-600"
                            />
                          </label>
                          <label className="space-y-0.5">
                            <div className="flex justify-between">
                              <span>CLIP</span>
                              <span className="font-mono tabular-nums">{lora.strengthClip.toFixed(2)}</span>
                            </div>
                            <input
                              type="range"
                              min={-2}
                              max={2}
                              step={0.05}
                              value={lora.strengthClip}
                              onChange={(e) => updateLora(lora.id, { strengthClip: Number(e.target.value) })}
                              className="w-full accent-indigo-600"
                            />
                          </label>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </>
          )}
        </div>
      </div>

      {/* Compiled ComfyUI API JSON Modal */}
      {showJsonModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 flex items-center justify-center p-4">
          <div className="w-full max-w-3xl rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 shadow-2xl overflow-hidden flex flex-col max-h-[85vh]">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200 dark:border-slate-800">
              <div>
                <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                  Compiled ComfyUI API JSON
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Live payload generated for {activeWorkflow?.name} including LoRA chain injections
                </p>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={copyWorkflowJson}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md bg-indigo-600 text-white hover:bg-indigo-500"
                >
                  {copiedJson ? <Check className="w-3.5 h-3.5" /> : <Download className="w-3.5 h-3.5" />}
                  {copiedJson ? 'Copied' : 'Copy JSON'}
                </button>
                <button
                  type="button"
                  onClick={() => setShowJsonModal(false)}
                  className="px-3 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200"
                >
                  Close
                </button>
              </div>
            </div>
            <pre className="p-4 overflow-auto text-xs font-mono text-slate-800 dark:text-slate-200 bg-slate-50 dark:bg-slate-950 flex-1">
              {compiledJson}
            </pre>
          </div>
        </div>
      )}

      {/* Gallery Source Picker Modal */}
      {showGalleryPicker && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 flex items-center justify-center p-4">
          <div className="w-full max-w-3xl rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 shadow-2xl overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200 dark:border-slate-800">
              <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                Select Source Image from Gallery
              </h3>
              <button
                type="button"
                onClick={() => setShowGalleryPicker(false)}
                className="px-3 py-1 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-700"
              >
                Cancel
              </button>
            </div>
            <div className="p-4 grid grid-cols-2 sm:grid-cols-4 gap-3 max-h-[65vh] overflow-y-auto">
              {gallery.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    onChange((prev) => ({ ...prev, sourceImageUrl: item.imageUrl, maskDataUrl: null }));
                    setShowGalleryPicker(false);
                  }}
                  className="group text-left rounded-lg border border-slate-200 dark:border-slate-800 overflow-hidden hover:border-indigo-500 transition-colors"
                >
                  <img
                    src={item.imageUrl}
                    alt={item.prompt}
                    referrerPolicy="no-referrer"
                    className="w-full h-32 object-cover"
                  />
                  <div className="p-2 text-[11px] text-slate-600 dark:text-slate-400 truncate">
                    {item.workflowName}
                  </div>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
