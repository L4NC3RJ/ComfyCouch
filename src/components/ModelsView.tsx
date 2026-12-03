import React, { useState } from 'react';
import { Plus, Trash2, RefreshCw, ShieldCheck, Cpu } from 'lucide-react';
import type { ComfyObjectSummary, LocalEngineSettings, LocalModelProfile } from '../types/studio';

interface ModelsViewProps {
  models: LocalModelProfile[];
  onAddModel: (model: LocalModelProfile) => void;
  onDeleteModel: (id: string) => void;
  engineSettings: LocalEngineSettings;
  onUpdateSettings: (patch: Partial<LocalEngineSettings>) => void;
  objectSummary: ComfyObjectSummary | null;
  onRefreshRemoteModels: () => void;
  isRefreshingRemote: boolean;
}

export const ModelsView: React.FC<ModelsViewProps> = ({
  models,
  onAddModel,
  onDeleteModel,
  engineSettings,
  onUpdateSettings,
  objectSummary,
  onRefreshRemoteModels,
  isRefreshingRemote,
}) => {
  const [name, setName] = useState('');
  const [family, setFamily] = useState<LocalModelProfile['family']>('SDXL');
  const [accelerator, setAccelerator] = useState<LocalModelProfile['accelerator']>('Snapdragon NPU (Hexagon)');
  const [quantization, setQuantization] = useState<LocalModelProfile['quantization']>('INT8 NPU');
  const [filename, setFilename] = useState('');

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !filename.trim()) return;
    onAddModel({
      id: `mdl-${Date.now()}`,
      name: name.trim(),
      family,
      accelerator,
      quantization,
      filename: filename.trim(),
      vramEstimateGb: family === 'SD 1.5' ? 2.2 : family === 'SDXL' ? 5.8 : 8.5,
      installed: true,
    });
    setName('');
    setFilename('');
  };

  return (
    <div className="space-y-6">
      {/* Local Dream Engine Settings */}
      <section className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100 flex items-center gap-2">
              <Cpu className="w-4 h-4 text-indigo-500" />
              Local Dream Inference & Accelerator Profile
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Configure quantization, tiling, and safety filter preferences mirrored from Local Dream
            </p>
          </div>
          <button
            type="button"
            onClick={onRefreshRemoteModels}
            disabled={isRefreshingRemote}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isRefreshingRemote ? 'animate-spin' : ''}`} />
            Sync Remote ComfyUI Models
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-2 border-t border-slate-100 dark:border-slate-800">
          <label className="space-y-1">
            <span className="text-xs font-medium text-slate-700 dark:text-slate-300">Default Precision</span>
            <select
              value={engineSettings.precision}
              onChange={(e) =>
                onUpdateSettings({ precision: e.target.value as LocalEngineSettings['precision'] })
              }
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
            >
              <option value="INT8 NPU">INT8 NPU (Snapdragon Hexagon)</option>
              <option value="W8A16">W8A16 (MNN Hybrid)</option>
              <option value="FP16">FP16 (GPU / ComfyUI)</option>
            </select>
          </label>

          <label className="space-y-1">
            <span className="text-xs font-medium text-slate-700 dark:text-slate-300">Max Tile Size</span>
            <select
              value={engineSettings.tileSize}
              onChange={(e) =>
                onUpdateSettings({ tileSize: Number(e.target.value) as LocalEngineSettings['tileSize'] })
              }
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs font-mono"
            >
              <option value={512}>512 × 512 (SD 1.5 Low VRAM)</option>
              <option value={768}>768 × 768 (Balanced)</option>
              <option value={1024}>1024 × 1024 (SDXL / Flux)</option>
            </select>
          </label>

          <label className="flex items-center justify-between rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3.5 py-2.5 cursor-pointer">
            <div className="flex items-center gap-2">
              <ShieldCheck className="w-4 h-4 text-slate-500" />
              <div>
                <div className="text-xs font-medium text-slate-900 dark:text-slate-100">
                  Safety Filter (opennsfw2)
                </div>
                <div className="text-[11px] text-slate-500">Toggle Local Dream content guard</div>
              </div>
            </div>
            <input
              type="checkbox"
              checked={engineSettings.safetyFilterEnabled}
              onChange={(e) => onUpdateSettings({ safetyFilterEnabled: e.target.checked })}
              className="accent-indigo-600 w-4 h-4"
            />
          </label>
        </div>
      </section>

      {/* Model Registry Table + Add Form */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <div className="lg:col-span-8 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 overflow-hidden">
          <div className="px-4 py-3 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Configured Models & Upscalers ({models.length})
            </h3>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 dark:bg-slate-950 text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                <tr>
                  <th className="px-4 py-2.5 font-medium">Model</th>
                  <th className="px-4 py-2.5 font-medium">Family</th>
                  <th className="px-4 py-2.5 font-medium">Target</th>
                  <th className="px-4 py-2.5 font-medium text-right">Est. Memory</th>
                  <th className="px-4 py-2.5 font-medium text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {models.map((m) => (
                  <tr key={m.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-2.5">
                      <div className="font-medium text-slate-900 dark:text-slate-100">{m.name}</div>
                      <div className="font-mono text-[11px] text-slate-400">{m.filename}</div>
                    </td>
                    <td className="px-4 py-2.5 text-slate-600 dark:text-slate-300">{m.family}</td>
                    <td className="px-4 py-2.5 text-slate-600 dark:text-slate-300">
                      {m.accelerator} · <span className="font-mono">{m.quantization}</span>
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono tabular-nums text-slate-600 dark:text-slate-300">
                      {m.vramEstimateGb.toFixed(1)} GB
                    </td>
                    <td className="px-4 py-2.5 text-right">
                      <button
                        type="button"
                        onClick={() => onDeleteModel(m.id)}
                        className="text-slate-400 hover:text-rose-500"
                        title="Remove model entry"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <form
          onSubmit={handleAdd}
          className="lg:col-span-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3"
        >
          <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">Register Custom Model</h3>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Display name (e.g. PonyXL v6)"
            className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
          />
          <input
            type="text"
            value={filename}
            onChange={(e) => setFilename(e.target.value)}
            placeholder="Filename (.safetensors / .mnn / .bin)"
            className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs font-mono"
          />
          <select
            value={family}
            onChange={(e) => setFamily(e.target.value as LocalModelProfile['family'])}
            className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
          >
            <option value="SD 1.5">SD 1.5</option>
            <option value="SDXL">SDXL</option>
            <option value="Flux / Z-Image">Flux / Z-Image</option>
            <option value="Upscaler">Upscaler</option>
            <option value="LoRA">LoRA</option>
          </select>
          <select
            value={accelerator}
            onChange={(e) => setAccelerator(e.target.value as LocalModelProfile['accelerator'])}
            className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
          >
            <option value="Snapdragon NPU (Hexagon)">Snapdragon NPU (Hexagon)</option>
            <option value="MNN CPU/GPU">MNN CPU/GPU</option>
            <option value="Browser Canvas">Browser Canvas</option>
            <option value="ComfyUI Remote">ComfyUI Remote</option>
          </select>
          <select
            value={quantization}
            onChange={(e) => setQuantization(e.target.value as LocalModelProfile['quantization'])}
            className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
          >
            <option value="INT8 NPU">INT8 NPU</option>
            <option value="W8A16">W8A16</option>
            <option value="FP16">FP16</option>
            <option value="FP32">FP32</option>
          </select>
          <button
            type="submit"
            className="w-full inline-flex items-center justify-center gap-1.5 px-4 py-2 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500"
          >
            <Plus className="w-3.5 h-3.5" />
            Add Model
          </button>
        </form>
      </div>

      {/* Live Remote ComfyUI Object Summary */}
      {objectSummary && (
        <section className="rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-3">
          <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            Live Models Discovered on Active ComfyUI Server
          </h3>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
            <div>
              <div className="font-medium text-slate-500 mb-1">Checkpoints ({objectSummary.checkpoints.length})</div>
              <ul className="space-y-1 font-mono text-slate-700 dark:text-slate-300 max-h-32 overflow-y-auto">
                {objectSummary.checkpoints.map((c) => (
                  <li key={c} className="truncate">{c}</li>
                ))}
              </ul>
            </div>
            <div>
              <div className="font-medium text-slate-500 mb-1">UNETs ({objectSummary.unets.length})</div>
              <ul className="space-y-1 font-mono text-slate-700 dark:text-slate-300 max-h-32 overflow-y-auto">
                {objectSummary.unets.map((c) => (
                  <li key={c} className="truncate">{c}</li>
                ))}
              </ul>
            </div>
            <div>
              <div className="font-medium text-slate-500 mb-1">LoRAs ({objectSummary.loras.length})</div>
              <ul className="space-y-1 font-mono text-slate-700 dark:text-slate-300 max-h-32 overflow-y-auto">
                {objectSummary.loras.map((c) => (
                  <li key={c} className="truncate">{c}</li>
                ))}
              </ul>
            </div>
          </div>
        </section>
      )}
    </div>
  );
};
