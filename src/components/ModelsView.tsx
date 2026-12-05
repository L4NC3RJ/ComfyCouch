import React, { useState } from 'react';
import {
  Cpu,
  Plus,
  HardDrive,
  ShieldCheck,
  Sliders,
  Check,
  Server,
} from 'lucide-react';
import type {
  ComfyObjectSummary,
  LocalEngineSettings,
  LocalModelProfile,
} from '../types/studio';

interface ModelsViewProps {
  localModels: LocalModelProfile[];
  onAddLocalModel: (model: LocalModelProfile) => void;
  onToggleModelInstalled: (id: string) => void;
  objectSummary: ComfyObjectSummary | null;
  engineSettings: LocalEngineSettings;
  onUpdateSettings: (updater: (prev: LocalEngineSettings) => LocalEngineSettings) => void;
}

export const ModelsView: React.FC<ModelsViewProps> = ({
  localModels,
  onAddLocalModel,
  onToggleModelInstalled,
  objectSummary,
  engineSettings,
  onUpdateSettings,
}) => {
  const [name, setName] = useState('');
  const [family, setFamily] = useState<LocalModelProfile['family']>('SDXL');
  const [accelerator, setAccelerator] =
    useState<LocalModelProfile['accelerator']>('Snapdragon NPU (Hexagon)');
  const [quantization, setQuantization] =
    useState<LocalModelProfile['quantization']>('W8A16');
  const [filename, setFilename] = useState('');
  const [vramGb, setVramGb] = useState('4.2');

  const handleRegister = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !filename.trim()) return;
    onAddLocalModel({
      id: `mdl-${Date.now()}`,
      name: name.trim(),
      family,
      accelerator,
      quantization,
      filename: filename.trim(),
      vramEstimateGb: Math.max(0.2, parseFloat(vramGb) || 2.0),
      installed: true,
    });
    setName('');
    setFilename('');
  };

  return (
    <div className="mx-auto max-w-[1440px] px-4 sm:px-6 py-6 space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-slate-200 dark:border-zinc-800 pb-4">
        <div>
          <h1 className="text-lg font-semibold text-slate-900 dark:text-zinc-100">
            Models & Local Dream Engine
          </h1>
          <p className="text-sm text-slate-500 dark:text-zinc-400">
            Configure quantized NPU/MNN weights, browser canvas tiling, safety filters, and remote ComfyUI checkpoints.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Left: Local Engine Settings + Register Form */}
        <div className="lg:col-span-5 space-y-5">
          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-4">
            <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
              <Sliders className="w-4 h-4 text-sky-600 dark:text-sky-400" />
              Local Dream Execution Settings
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Quantization Precision
                </label>
                <select
                  value={engineSettings.precision}
                  onChange={(e) =>
                    onUpdateSettings((prev) => ({
                      ...prev,
                      precision: e.target.value as LocalEngineSettings['precision'],
                    }))
                  }
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
                >
                  <option value="INT8 NPU">INT8 NPU (Snapdragon QNN)</option>
                  <option value="W8A16">W8A16 (MNN Hybrid)</option>
                  <option value="FP16">FP16 (Full Half-Precision)</option>
                </select>
              </div>
              <div>
                <label className="block text-xs text-slate-500 dark:text-zinc-400 mb-1">
                  Decode Tile Size
                </label>
                <select
                  value={engineSettings.tileSize}
                  onChange={(e) =>
                    onUpdateSettings((prev) => ({
                      ...prev,
                      tileSize: Number(e.target.value) as LocalEngineSettings['tileSize'],
                    }))
                  }
                  className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100 tabular-nums"
                >
                  <option value={512}>512 px tiles</option>
                  <option value={768}>768 px tiles</option>
                  <option value={1024}>1024 px tiles</option>
                </select>
              </div>
            </div>

            <div className="space-y-2.5 pt-1">
              <label className="flex items-start justify-between gap-3 rounded-md border border-slate-200 dark:border-zinc-800 px-3 py-2.5 cursor-pointer">
                <div>
                  <div className="flex items-center gap-1.5 text-xs font-medium text-slate-800 dark:text-zinc-200">
                    <ShieldCheck className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400" />
                    Safety Filter Check
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-zinc-400">
                    Runs lightweight prompt screening on local studio runs.
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={engineSettings.safetyFilterEnabled}
                  onChange={(e) =>
                    onUpdateSettings((prev) => ({ ...prev, safetyFilterEnabled: e.target.checked }))
                  }
                  className="mt-0.5 rounded border-slate-300 dark:border-zinc-700 accent-sky-600"
                />
              </label>

              <label className="flex items-start justify-between gap-3 rounded-md border border-slate-200 dark:border-zinc-800 px-3 py-2.5 cursor-pointer">
                <div>
                  <div className="text-xs font-medium text-slate-800 dark:text-zinc-200">
                    Keep Media In Memory Only
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-zinc-400">
                    Skip persisting generated images into browser localStorage.
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={engineSettings.keepMediaInMemoryOnly}
                  onChange={(e) =>
                    onUpdateSettings((prev) => ({
                      ...prev,
                      keepMediaInMemoryOnly: e.target.checked,
                    }))
                  }
                  className="mt-0.5 rounded border-slate-300 dark:border-zinc-700 accent-sky-600"
                />
              </label>

              <label className="flex items-start justify-between gap-3 rounded-md border border-slate-200 dark:border-zinc-800 px-3 py-2.5 cursor-pointer">
                <div>
                  <div className="text-xs font-medium text-slate-800 dark:text-zinc-200">
                    Auto-Retry HTTPS Fallback
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-zinc-400">
                    Retry insecure endpoints via server proxy when mixed content applies.
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={engineSettings.autoRetryHttps}
                  onChange={(e) =>
                    onUpdateSettings((prev) => ({ ...prev, autoRetryHttps: e.target.checked }))
                  }
                  className="mt-0.5 rounded border-slate-300 dark:border-zinc-700 accent-sky-600"
                />
              </label>
            </div>
          </div>

          <form
            onSubmit={handleRegister}
            className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-3"
          >
            <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
              <Plus className="w-4 h-4 text-sky-600 dark:text-sky-400" />
              Register Local / Custom Model
            </div>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Display name (e.g. Pony Diffusion V6 NPU)"
              className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs text-slate-900 dark:text-zinc-100"
            />
            <input
              type="text"
              value={filename}
              onChange={(e) => setFilename(e.target.value)}
              placeholder="Model filename (e.g. pony_v6_qnn.bin)"
              className="w-full rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-3 py-2 text-xs font-mono text-slate-900 dark:text-zinc-100"
            />
            <div className="grid grid-cols-2 gap-2">
              <select
                value={family}
                onChange={(e) => setFamily(e.target.value as LocalModelProfile['family'])}
                className="rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
              >
                <option value="SD 1.5">SD 1.5</option>
                <option value="SDXL">SDXL</option>
                <option value="Flux / Z-Image">Flux / Z-Image</option>
                <option value="Upscaler">Upscaler</option>
                <option value="LoRA">LoRA</option>
              </select>
              <select
                value={accelerator}
                onChange={(e) =>
                  setAccelerator(e.target.value as LocalModelProfile['accelerator'])
                }
                className="rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
              >
                <option value="Snapdragon NPU (Hexagon)">Snapdragon NPU (Hexagon)</option>
                <option value="MNN CPU/GPU">MNN CPU/GPU</option>
                <option value="Browser Canvas">Browser Canvas</option>
                <option value="ComfyUI Remote">ComfyUI Remote</option>
              </select>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <select
                value={quantization}
                onChange={(e) =>
                  setQuantization(e.target.value as LocalModelProfile['quantization'])
                }
                className="rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100"
              >
                <option value="INT8 NPU">INT8 NPU</option>
                <option value="W8A16">W8A16</option>
                <option value="FP16">FP16</option>
                <option value="FP32">FP32</option>
              </select>
              <input
                type="number"
                step="0.1"
                min="0.1"
                value={vramGb}
                onChange={(e) => setVramGb(e.target.value)}
                placeholder="VRAM (GB)"
                className="rounded-md border border-slate-300 dark:border-zinc-700 bg-white dark:bg-zinc-950 px-2.5 py-2 text-xs text-slate-900 dark:text-zinc-100 tabular-nums"
              />
            </div>
            <button
              type="submit"
              disabled={!name.trim() || !filename.trim()}
              className="w-full rounded-md bg-sky-600 hover:bg-sky-700 disabled:opacity-50 px-3 py-2 text-xs font-medium text-white whitespace-nowrap"
            >
              Add Model Profile
            </button>
          </form>
        </div>

        {/* Right: Local Model Inventory + Remote ComfyUI Object Info */}
        <div className="lg:col-span-7 space-y-5">
          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200 dark:border-zinc-800">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
                <HardDrive className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                Model Inventory
              </div>
              <span className="text-xs text-slate-500 dark:text-zinc-400 tabular-nums">
                {localModels.filter((m) => m.installed).length} / {localModels.length} active
              </span>
            </div>

            <div className="divide-y divide-slate-200 dark:divide-zinc-800">
              {localModels.map((model) => (
                <div
                  key={model.id}
                  className="px-4 py-3 flex flex-wrap items-center justify-between gap-3"
                >
                  <div className="min-w-0">
                    <div className="text-sm font-medium text-slate-900 dark:text-zinc-100 truncate">
                      {model.name}
                    </div>
                    <div className="text-xs text-slate-500 dark:text-zinc-400 flex flex-wrap items-center gap-1.5 mt-0.5">
                      <span>{model.family}</span>
                      <span>·</span>
                      <span>{model.accelerator}</span>
                      <span>·</span>
                      <span>{model.quantization}</span>
                      <span>·</span>
                      <span className="tabular-nums">{model.vramEstimateGb.toFixed(1)} GB</span>
                    </div>
                    <div className="text-[11px] font-mono text-slate-400 dark:text-zinc-500 truncate mt-0.5">
                      {model.filename}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onToggleModelInstalled(model.id)}
                    className={`inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1.5 text-xs font-medium whitespace-nowrap shrink-0 transition-colors ${
                      model.installed
                        ? 'border-emerald-200 dark:border-emerald-900/60 bg-emerald-50 dark:bg-emerald-950/30 text-emerald-700 dark:text-emerald-300'
                        : 'border-slate-200 dark:border-zinc-700 text-slate-600 dark:text-zinc-400 hover:bg-slate-50 dark:hover:bg-zinc-800'
                    }`}
                  >
                    {model.installed && <Check className="w-3.5 h-3.5" />}
                    {model.installed ? 'Enabled' : 'Enable'}
                  </button>
                </div>
              ))}
            </div>
          </div>

          <div className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-900 dark:text-zinc-100">
                <Server className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                Remote ComfyUI Discovered Assets
              </div>
              <span className="text-xs text-slate-500 dark:text-zinc-400">
                {objectSummary ? 'Synced from /object_info' : 'Connect a workstation to sync'}
              </span>
            </div>

            {objectSummary ? (
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                {[
                  { label: 'Checkpoints', list: objectSummary.checkpoints },
                  { label: 'UNETs', list: objectSummary.unets },
                  { label: 'VAEs', list: objectSummary.vaes },
                  { label: 'LoRAs', list: objectSummary.loras },
                  { label: 'Upscalers', list: objectSummary.upscalers },
                  { label: 'CLIPs', list: objectSummary.clips },
                  { label: 'Samplers', list: objectSummary.samplers },
                  { label: 'Schedulers', list: objectSummary.schedulers },
                ].map((group) => (
                  <div
                    key={group.label}
                    className="rounded-md border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-950 p-2.5"
                  >
                    <div className="text-xs text-slate-500 dark:text-zinc-400">{group.label}</div>
                    <div className="text-base font-semibold text-slate-900 dark:text-zinc-100 tabular-nums">
                      {group.list.length}
                    </div>
                  </div>
                ))}
              </div>
            ) : (
              <div className="rounded-md border border-dashed border-slate-200 dark:border-zinc-800 px-4 py-6 text-center text-xs text-slate-500 dark:text-zinc-400 flex flex-col items-center gap-2">
                <Cpu className="w-5 h-5 text-slate-400 dark:text-zinc-500" />
                <span>
                  No remote workstation synced yet. Test and connect a ComfyUI workstation in the Workstations tab to populate live checkpoints, UNETs, and LoRAs.
                </span>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
