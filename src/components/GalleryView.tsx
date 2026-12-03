import React, { useMemo, useState } from 'react';
import {
  Search,
  Download,
  Trash2,
  Maximize2,
  X,
  ChevronLeft,
  ChevronRight,
  Copy,
  Check,
  Wand2,
  Brush,
  ArrowUpRight,
  CheckSquare,
} from 'lucide-react';
import type { GalleryItem, GenerationMode } from '../types/studio';

interface GalleryViewProps {
  items: GalleryItem[];
  onDeleteItems: (ids: string[]) => void;
  onUndoDelete: () => void;
  canUndoDelete: boolean;
  onSendToStudio: (item: GalleryItem, targetMode: 'img2img' | 'inpaint' | 'upscale') => void;
}

export const GalleryView: React.FC<GalleryViewProps> = ({
  items,
  onDeleteItems,
  onUndoDelete,
  canUndoDelete,
  onSendToStudio,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [modeFilter, setModeFilter] = useState<'all' | GenerationMode>('all');
  const [selectMode, setSelectMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [viewerIndex, setViewerIndex] = useState<number | null>(null);
  const [fitMode, setFitMode] = useState<'contain' | 'cover'>('contain');
  const [copiedSeed, setCopiedSeed] = useState(false);

  const filtered = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return items.filter((item) => {
      if (modeFilter !== 'all' && item.mode !== modeFilter) return false;
      if (!q) return true;
      return (
        item.prompt.toLowerCase().includes(q) ||
        item.model.toLowerCase().includes(q) ||
        item.workflowName.toLowerCase().includes(q)
      );
    });
  }, [items, searchQuery, modeFilter]);

  const activeItem = viewerIndex !== null ? filtered[viewerIndex] ?? null : null;

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const downloadImage = (item: GalleryItem) => {
    const a = document.createElement('a');
    a.href = item.imageUrl;
    a.download = `comfycouch_${item.mode}_${item.seed}.png`;
    a.click();
  };

  const handleBatchDownload = () => {
    items.filter((i) => selectedIds.includes(i.id)).forEach(downloadImage);
  };

  const handleBatchDelete = () => {
    if (selectedIds.length === 0) return;
    onDeleteItems(selectedIds);
    setSelectedIds([]);
    setSelectMode(false);
  };

  const copySeed = async (seed: number) => {
    await navigator.clipboard.writeText(String(seed));
    setCopiedSeed(true);
    setTimeout(() => setCopiedSeed(false), 1500);
  };

  return (
    <div className="space-y-4">
      {/* Search, Filter & Batch Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-slate-200 dark:border-slate-800">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative">
            <Search className="w-3.5 h-3.5 absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search prompts, models, workflows..."
              className="pl-8 pr-3 py-1.5 text-xs rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 w-64"
            />
          </div>

          <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
            {(['all', 'txt2img', 'img2img', 'inpaint', 'upscale'] as const).map((m) => (
              <button
                key={m}
                type="button"
                onClick={() => setModeFilter(m)}
                className={`px-2.5 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  modeFilter === m
                    ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 shadow-xs'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                {m === 'all' ? 'All' : m}
              </button>
            ))}
          </div>
        </div>

        <div className="flex items-center gap-2">
          {canUndoDelete && (
            <button
              type="button"
              onClick={onUndoDelete}
              className="px-3 py-1.5 text-xs font-medium rounded-lg border border-amber-500/40 bg-amber-500/10 text-amber-600 dark:text-amber-400 whitespace-nowrap shrink-0"
            >
              Undo Delete
            </button>
          )}

          {selectMode && selectedIds.length > 0 && (
            <>
              <button
                type="button"
                onClick={handleBatchDownload}
                className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium rounded-lg bg-indigo-600 text-white whitespace-nowrap shrink-0"
              >
                <Download className="w-3.5 h-3.5" />
                Save ({selectedIds.length})
              </button>
              <button
                type="button"
                onClick={handleBatchDelete}
                className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium rounded-lg bg-rose-600 text-white whitespace-nowrap shrink-0"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Delete ({selectedIds.length})
              </button>
            </>
          )}

          <button
            type="button"
            onClick={() => {
              setSelectMode((v) => !v);
              setSelectedIds([]);
            }}
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border whitespace-nowrap shrink-0 ${
              selectMode
                ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                : 'border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-200'
            }`}
          >
            <CheckSquare className="w-3.5 h-3.5" />
            {selectMode ? 'Done' : 'Batch Select'}
          </button>
        </div>
      </div>

      {/* Adaptive Media Grid */}
      {filtered.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 dark:border-slate-800 p-12 text-center">
          <p className="text-sm font-medium text-slate-700 dark:text-slate-300">No media items match your filter</p>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            Generate or upscale images in Studio, or clear your search filter.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {filtered.map((item, idx) => {
            const selected = selectedIds.includes(item.id);
            return (
              <div
                key={item.id}
                onClick={() => (selectMode ? toggleSelect(item.id) : setViewerIndex(idx))}
                className={`group relative rounded-xl border overflow-hidden cursor-pointer bg-white dark:bg-slate-900 transition-colors ${
                  selected
                    ? 'border-indigo-500 ring-2 ring-indigo-500/30'
                    : 'border-slate-200 dark:border-slate-800 hover:border-slate-300 dark:hover:border-slate-700'
                }`}
              >
                <div className="relative aspect-[4/3] bg-slate-100 dark:bg-slate-950 overflow-hidden">
                  <img
                    src={item.imageUrl}
                    alt={item.prompt}
                    referrerPolicy="no-referrer"
                    className="w-full h-full object-cover transition-transform duration-200 group-hover:scale-[1.02]"
                  />
                  {selectMode && (
                    <div className="absolute top-2 left-2">
                      <input
                        type="checkbox"
                        checked={selected}
                        onChange={() => toggleSelect(item.id)}
                        onClick={(e) => e.stopPropagation()}
                        className="w-4 h-4 accent-indigo-600"
                      />
                    </div>
                  )}
                </div>
                <div className="p-3 space-y-1">
                  <div className="text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                    {item.workflowName}
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-slate-400 font-mono tabular-nums truncate">
                    {item.mode} · {item.width}×{item.height} · seed {item.seed}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* ComfyChair Fullscreen Media Lightbox + Metadata */}
      {activeItem && viewerIndex !== null && (
        <div className="fixed inset-0 z-50 bg-slate-950/90 flex items-center justify-center p-4">
          <div className="w-full max-w-6xl h-[88vh] rounded-xl border border-slate-800 bg-slate-900 text-slate-100 overflow-hidden grid grid-cols-1 lg:grid-cols-12">
            {/* Image Stage */}
            <div className="lg:col-span-8 relative bg-slate-950 flex items-center justify-center overflow-hidden">
              <img
                src={activeItem.imageUrl}
                alt={activeItem.prompt}
                referrerPolicy="no-referrer"
                className={`w-full h-full ${fitMode === 'contain' ? 'object-contain' : 'object-cover'}`}
              />

              <button
                type="button"
                disabled={viewerIndex <= 0}
                onClick={() => setViewerIndex((v) => (v !== null && v > 0 ? v - 1 : v))}
                className="absolute left-3 top-1/2 -translate-y-1/2 p-2 rounded-lg bg-slate-900/80 text-white hover:bg-slate-800 disabled:opacity-30"
              >
                <ChevronLeft className="w-5 h-5" />
              </button>
              <button
                type="button"
                disabled={viewerIndex >= filtered.length - 1}
                onClick={() => setViewerIndex((v) => (v !== null && v < filtered.length - 1 ? v + 1 : v))}
                className="absolute right-3 top-1/2 -translate-y-1/2 p-2 rounded-lg bg-slate-900/80 text-white hover:bg-slate-800 disabled:opacity-30"
              >
                <ChevronRight className="w-5 h-5" />
              </button>

              <button
                type="button"
                onClick={() => setFitMode((m) => (m === 'contain' ? 'cover' : 'contain'))}
                className="absolute bottom-3 right-3 inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg bg-slate-900/85 text-slate-200 hover:bg-slate-800"
              >
                <Maximize2 className="w-3.5 h-3.5" />
                {fitMode === 'contain' ? 'Fill Frame' : 'Fit Image'}
              </button>
            </div>

            {/* Metadata & Send-To Actions */}
            <div className="lg:col-span-4 p-5 flex flex-col justify-between border-l border-slate-800 overflow-y-auto">
              <div className="space-y-4">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">{activeItem.workflowName}</h3>
                  <button
                    type="button"
                    onClick={() => setViewerIndex(null)}
                    className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>

                <div className="space-y-1">
                  <span className="text-xs font-medium text-slate-400">Prompt</span>
                  <p className="text-xs text-slate-200 leading-relaxed bg-slate-950 p-3 rounded-lg border border-slate-800">
                    {activeItem.prompt || 'No prompt recorded (upscale workflow)'}
                  </p>
                </div>

                {activeItem.negativePrompt && (
                  <div className="space-y-1">
                    <span className="text-xs font-medium text-slate-400">Negative Prompt</span>
                    <p className="text-xs text-slate-400 leading-relaxed bg-slate-950 p-3 rounded-lg border border-slate-800">
                      {activeItem.negativePrompt}
                    </p>
                  </div>
                )}

                <div className="grid grid-cols-2 gap-2.5 text-xs pt-2 border-t border-slate-800">
                  <div>
                    <span className="text-slate-400 block">Model</span>
                    <span className="font-mono text-slate-200 break-all">{activeItem.model}</span>
                  </div>
                  <div>
                    <span className="text-slate-400 block">Dimensions</span>
                    <span className="font-mono tabular-nums text-slate-200">
                      {activeItem.width}×{activeItem.height}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 block">Sampler / Sched</span>
                    <span className="font-mono text-slate-200">
                      {activeItem.sampler} · {activeItem.scheduler}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400 block">Steps / CFG</span>
                    <span className="font-mono tabular-nums text-slate-200">
                      {activeItem.steps} · {activeItem.cfg}
                    </span>
                  </div>
                  <div className="col-span-2 flex items-center justify-between pt-1">
                    <span className="text-slate-400">Seed: <span className="font-mono tabular-nums text-slate-200">{activeItem.seed}</span></span>
                    <button
                      type="button"
                      onClick={() => copySeed(activeItem.seed)}
                      className="inline-flex items-center gap-1 text-indigo-400 hover:underline"
                    >
                      {copiedSeed ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                      {copiedSeed ? 'Copied' : 'Copy Seed'}
                    </button>
                  </div>
                </div>
              </div>

              <div className="space-y-2 pt-4 border-t border-slate-800 mt-4">
                <div className="grid grid-cols-3 gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      onSendToStudio(activeItem, 'img2img');
                      setViewerIndex(null);
                    }}
                    className="inline-flex items-center justify-center gap-1 px-2.5 py-2 text-xs font-medium rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-100"
                  >
                    <Wand2 className="w-3.5 h-3.5" />
                    Img2Img
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      onSendToStudio(activeItem, 'inpaint');
                      setViewerIndex(null);
                    }}
                    className="inline-flex items-center justify-center gap-1 px-2.5 py-2 text-xs font-medium rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-100"
                  >
                    <Brush className="w-3.5 h-3.5" />
                    Inpaint
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      onSendToStudio(activeItem, 'upscale');
                      setViewerIndex(null);
                    }}
                    className="inline-flex items-center justify-center gap-1 px-2.5 py-2 text-xs font-medium rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-100"
                  >
                    <ArrowUpRight className="w-3.5 h-3.5" />
                    Upscale
                  </button>
                </div>

                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => downloadImage(activeItem)}
                    className="flex-1 inline-flex items-center justify-center gap-1.5 px-3 py-2 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500"
                  >
                    <Download className="w-3.5 h-3.5" />
                    Download PNG
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      onDeleteItems([activeItem.id]);
                      setViewerIndex(null);
                    }}
                    className="px-3 py-2 text-xs font-medium rounded-lg border border-rose-500/40 text-rose-400 hover:bg-rose-950/40"
                  >
                    Delete
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
