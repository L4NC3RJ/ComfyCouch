import React, { useMemo, useRef, useState } from 'react';
import { BookMarked, Plus, Minus, Sparkles } from 'lucide-react';
import { TAG_DICTIONARY } from '../data/presets';
import type { PromptPreset } from '../types/studio';

interface PromptEditorProps {
  positivePrompt: string;
  negativePrompt: string;
  onPositiveChange: (val: string) => void;
  onNegativeChange: (val: string) => void;
  presets: PromptPreset[];
  onSavePreset: (name: string) => void;
  onApplyPreset: (preset: PromptPreset) => void;
}

export const PromptEditor: React.FC<PromptEditorProps> = ({
  positivePrompt,
  negativePrompt,
  onPositiveChange,
  onNegativeChange,
  presets,
  onSavePreset,
  onApplyPreset,
}) => {
  const [activeTab, setActiveTab] = useState<'positive' | 'negative'>('positive');
  const [showLibrary, setShowLibrary] = useState(false);
  const [presetSearch, setPresetSearch] = useState('');
  const [newPresetName, setNewPresetName] = useState('');
  const [selectedTagIdx, setSelectedTagIdx] = useState(0);
  const textareaRef = useRef<HTMLTextAreaElement>(null);

  const currentValue = activeTab === 'positive' ? positivePrompt : negativePrompt;
  const setCurrentValue = activeTab === 'positive' ? onPositiveChange : onNegativeChange;

  // Local Dream Tag Autocomplete matching the last comma-separated token
  const { queryToken, suggestions } = useMemo(() => {
    const parts = currentValue.split(',');
    const rawLast = (parts[parts.length - 1] ?? '').trim().toLowerCase().replace(/^[([ ]+/, '');
    if (rawLast.length < 2) {
      return { queryToken: '', suggestions: [] };
    }
    const matches = TAG_DICTIONARY.filter((item) => item.tag.toLowerCase().includes(rawLast)).slice(0, 6);
    return { queryToken: rawLast, suggestions: matches };
  }, [currentValue]);

  const insertTag = (tag: string) => {
    const parts = currentValue.split(',');
    parts[parts.length - 1] = (parts.length > 1 ? ' ' : '') + tag;
    const next = parts.join(',') + ', ';
    setCurrentValue(next);
    setSelectedTagIdx(0);
    textareaRef.current?.focus();
  };

  // Local Dream Prompt Weight adjustment on current selection or last tag
  const adjustWeight = (delta: number) => {
    const el = textareaRef.current;
    if (!el) return;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const selected = currentValue.slice(start, end).trim();
    if (!selected) return;

    const weightedMatch = selected.match(/^\((.+):([\d.]+)\)$/);
    let replacement: string;
    if (weightedMatch) {
      const inner = weightedMatch[1];
      const nextWeight = Math.max(0.2, Math.min(2.0, Number((parseFloat(weightedMatch[2]) + delta).toFixed(1))));
      replacement = nextWeight === 1.0 ? inner : `(${inner}:${nextWeight})`;
    } else {
      const nextWeight = Number((1.0 + delta).toFixed(1));
      replacement = `(${selected}:${nextWeight})`;
    }
    const updated = currentValue.slice(0, start) + replacement + currentValue.slice(end);
    setCurrentValue(updated);
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (suggestions.length > 0) {
      if (e.key === 'ArrowDown') {
        e.preventDefault();
        setSelectedTagIdx((prev) => (prev + 1) % suggestions.length);
        return;
      }
      if (e.key === 'ArrowUp') {
        e.preventDefault();
        setSelectedTagIdx((prev) => (prev - 1 + suggestions.length) % suggestions.length);
        return;
      }
      if (e.key === 'Tab' || (e.key === 'Enter' && !e.shiftKey)) {
        e.preventDefault();
        const chosen = suggestions[selectedTagIdx] ?? suggestions[0];
        if (chosen) insertTag(chosen.tag);
        return;
      }
    }
    if ((e.ctrlKey || e.metaKey) && e.key === 'ArrowUp') {
      e.preventDefault();
      adjustWeight(0.1);
    } else if ((e.ctrlKey || e.metaKey) && e.key === 'ArrowDown') {
      e.preventDefault();
      adjustWeight(-0.1);
    }
  };

  const filteredPresets = useMemo(() => {
    const q = presetSearch.trim().toLowerCase();
    if (!q) return presets;
    return presets.filter(
      (p) =>
        p.name.toLowerCase().includes(q) ||
        p.positive.toLowerCase().includes(q) ||
        p.tags.some((t) => t.toLowerCase().includes(q))
    );
  }, [presets, presetSearch]);

  return (
    <div className="space-y-2.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-800/80">
          <button
            type="button"
            onClick={() => setActiveTab('positive')}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              activeTab === 'positive'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Positive Prompt
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('negative')}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              activeTab === 'negative'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Negative Prompt
          </button>
        </div>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => adjustWeight(-0.1)}
            title="Decrease selected tag weight (Ctrl+Down)"
            className="inline-flex items-center gap-1 px-2 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
          >
            <Minus className="w-3 h-3" />
            Weight
          </button>
          <button
            type="button"
            onClick={() => adjustWeight(0.1)}
            title="Increase selected tag weight (Ctrl+Up)"
            className="inline-flex items-center gap-1 px-2 py-1.5 text-xs font-medium rounded-md border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
          >
            <Plus className="w-3 h-3" />
            Weight
          </button>
          <button
            type="button"
            onClick={() => setShowLibrary((v) => !v)}
            className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs font-medium rounded-md border transition-colors whitespace-nowrap shrink-0 ${
              showLibrary
                ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600 dark:text-indigo-400'
                : 'border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            <BookMarked className="w-3.5 h-3.5" />
            Prompt Library
          </button>
        </div>
      </div>

      <div className="relative">
        <textarea
          ref={textareaRef}
          rows={4}
          value={currentValue}
          onChange={(e) => setCurrentValue(e.target.value)}
          onKeyDown={handleKeyDown}
          placeholder={
            activeTab === 'positive'
              ? 'Describe your scene... Type 2+ letters for tag autocomplete (Tab to insert), highlight words and click +/- Weight.'
              : 'Elements to exclude (e.g., blurry, watermark, low contrast, oversaturated)...'
          }
          className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950 px-3.5 py-2.5 text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/40 focus:border-indigo-500 resize-y"
        />

        {/* Local Dream Tag Autocomplete Popover */}
        {queryToken && suggestions.length > 0 && (
          <div className="absolute left-0 right-0 z-20 mt-1 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 shadow-lg overflow-hidden">
            <div className="px-3 py-1.5 border-b border-slate-100 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400 flex items-center justify-between">
              <span>Tag suggestions for "{queryToken}"</span>
              <span>Tab or Enter to insert</span>
            </div>
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {suggestions.map((item, idx) => (
                <button
                  key={item.tag}
                  type="button"
                  onClick={() => insertTag(item.tag)}
                  className={`w-full flex items-center justify-between px-3 py-2 text-left text-xs transition-colors ${
                    idx === selectedTagIdx
                      ? 'bg-indigo-50 dark:bg-indigo-950/60 text-indigo-700 dark:text-indigo-300'
                      : 'text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800/70'
                  }`}
                >
                  <span className="font-medium">{item.tag}</span>
                  <span className="text-slate-400 dark:text-slate-500 font-mono tabular-nums">
                    {item.category} · {item.usageCount}
                  </span>
                </button>
              ))}
            </div>
          </div>
        )}
      </div>

      <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
        <span>
          Select text and use <kbd className="font-mono">Ctrl+Up/Down</kbd> for <code className="font-mono">(tag:1.2)</code> weights
        </span>
        <span className="font-mono tabular-nums">{currentValue.length} chars</span>
      </div>

      {/* ComfyChair Prompt Library Panel */}
      {showLibrary && (
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900/70 p-3 space-y-3">
          <div className="flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={presetSearch}
              onChange={(e) => setPresetSearch(e.target.value)}
              placeholder="Search saved prompts or tags..."
              className="flex-1 min-w-[180px] rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-950 px-3 py-1.5 text-xs text-slate-900 dark:text-slate-100"
            />
            <div className="flex items-center gap-1.5">
              <input
                type="text"
                value={newPresetName}
                onChange={(e) => setNewPresetName(e.target.value)}
                placeholder="New preset name..."
                className="w-40 rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-950 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
              />
              <button
                type="button"
                onClick={() => {
                  if (!newPresetName.trim()) return;
                  onSavePreset(newPresetName.trim());
                  setNewPresetName('');
                }}
                className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium rounded-md bg-indigo-600 text-white hover:bg-indigo-500 whitespace-nowrap shrink-0"
              >
                <Sparkles className="w-3 h-3" />
                Save Current
              </button>
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-2 max-h-56 overflow-y-auto">
            {filteredPresets.map((preset) => (
              <button
                key={preset.id}
                type="button"
                onClick={() => onApplyPreset(preset)}
                className="text-left p-2.5 rounded-md border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950 hover:border-indigo-500/60 transition-colors"
              >
                <div className="flex items-center justify-between gap-2 mb-1">
                  <span className="text-xs font-semibold text-slate-900 dark:text-slate-100 truncate">
                    {preset.name}
                  </span>
                  <span className="text-[11px] text-slate-400 font-mono shrink-0">
                    {preset.tags.join(' · ')}
                  </span>
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400 line-clamp-2">{preset.positive}</p>
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
