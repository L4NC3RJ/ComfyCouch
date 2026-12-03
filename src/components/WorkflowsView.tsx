import React, { useMemo, useState } from 'react';
import {
  Plus,
  Upload,
  Download,
  Trash2,
  GitBranch,
  Sliders,
  Network,
  Link2,
  Check,
  AlertCircle,
} from 'lucide-react';
import { NODE_CATALOG } from '../data/presets';
import { parseImportedWorkflowJson } from '../utils/comfyCompiler';
import type { FieldMapping, WorkflowNode, WorkflowTemplate } from '../types/studio';

interface WorkflowsViewProps {
  workflows: WorkflowTemplate[];
  onSaveWorkflow: (wf: WorkflowTemplate) => void;
  onDeleteWorkflow: (id: string) => void;
  onUseInStudio: (wf: WorkflowTemplate) => void;
}

type EditorMode = 'graph' | 'values' | 'structure' | 'map';

const STUDIO_FIELD_OPTIONS: Array<{ value: FieldMapping['studioField']; label: string }> = [
  { value: 'positive_prompt', label: 'Positive Prompt' },
  { value: 'negative_prompt', label: 'Negative Prompt' },
  { value: 'seed', label: 'Seed' },
  { value: 'steps', label: 'Steps' },
  { value: 'cfg', label: 'CFG Scale' },
  { value: 'sampler_name', label: 'Sampler' },
  { value: 'scheduler', label: 'Scheduler' },
  { value: 'width', label: 'Width' },
  { value: 'height', label: 'Height' },
  { value: 'denoise', label: 'Denoise' },
  { value: 'ckpt_name', label: 'Checkpoint Model' },
  { value: 'unet_name', label: 'UNET Model' },
  { value: 'vae_name', label: 'VAE Model' },
  { value: 'source_image', label: 'Source Image' },
  { value: 'mask_image', label: 'Mask Image' },
  { value: 'upscale_model', label: 'Upscale Model' },
  { value: 'video_length', label: 'Video Length (4n+1)' },
  { value: 'fps', label: 'Video FPS' },
];

export const WorkflowsView: React.FC<WorkflowsViewProps> = ({
  workflows,
  onSaveWorkflow,
  onDeleteWorkflow,
  onUseInStudio,
}) => {
  const [selectedId, setSelectedId] = useState<string>(workflows[0]?.id ?? '');
  const [editorMode, setEditorMode] = useState<EditorMode>('graph');
  const [showImport, setShowImport] = useState(false);
  const [importName, setImportName] = useState('');
  const [importJson, setImportJson] = useState('');
  const [importError, setImportError] = useState<string | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const selectedWorkflow = useMemo(
    () => workflows.find((w) => w.id === selectedId) ?? workflows[0],
    [workflows, selectedId]
  );

  const edges = useMemo(() => {
    if (!selectedWorkflow) return [];
    const result: Array<{ fromId: string; toId: string; label: string }> = [];
    for (const node of selectedWorkflow.nodes) {
      for (const [key, val] of Object.entries(node.inputs)) {
        if (Array.isArray(val) && val.length >= 2 && typeof val[0] === 'string') {
          result.push({ fromId: val[0], toId: node.id, label: key });
        }
      }
    }
    return result;
  }, [selectedWorkflow]);

  const updateNodeInput = (nodeId: string, key: string, rawValue: string) => {
    if (!selectedWorkflow) return;
    const updatedNodes = selectedWorkflow.nodes.map((node) => {
      if (node.id !== nodeId) return node;
      const existing = node.inputs[key];
      let nextVal: unknown = rawValue;
      if (typeof existing === 'number') {
        const parsed = Number(rawValue);
        nextVal = Number.isNaN(parsed) ? existing : parsed;
      } else if (typeof existing === 'boolean') {
        nextVal = rawValue === 'true';
      }
      return { ...node, inputs: { ...node.inputs, [key]: nextVal } };
    });
    onSaveWorkflow({ ...selectedWorkflow, nodes: updatedNodes });
  };

  const addNodeFromCatalog = (catalogIdx: number) => {
    if (!selectedWorkflow) return;
    const spec = NODE_CATALOG[catalogIdx];
    if (!spec) return;
    const numericIds = selectedWorkflow.nodes.map((n) => Number(n.id)).filter((n) => !Number.isNaN(n));
    const nextId = String((numericIds.length ? Math.max(...numericIds) : 20) + 1);
    const col = selectedWorkflow.nodes.length % 4;
    const row = Math.floor(selectedWorkflow.nodes.length / 4);
    const newNode: WorkflowNode = {
      id: nextId,
      class_type: spec.class_type,
      title: spec.title,
      position: { x: 40 + col * 280, y: 80 + row * 190 },
      inputs: JSON.parse(JSON.stringify(spec.defaultInputs)),
    };
    onSaveWorkflow({ ...selectedWorkflow, nodes: [...selectedWorkflow.nodes, newNode] });
  };

  const removeNode = (nodeId: string) => {
    if (!selectedWorkflow) return;
    onSaveWorkflow({
      ...selectedWorkflow,
      nodes: selectedWorkflow.nodes.filter((n) => n.id !== nodeId),
      mappings: selectedWorkflow.mappings.filter((m) => m.nodeId !== nodeId),
    });
  };

  const addMapping = () => {
    if (!selectedWorkflow || selectedWorkflow.nodes.length === 0) return;
    const firstNode = selectedWorkflow.nodes[0];
    const firstKey = Object.keys(firstNode.inputs)[0] || 'text';
    const nextMap: FieldMapping = {
      studioField: 'positive_prompt',
      label: 'Positive Prompt',
      nodeId: firstNode.id,
      inputKey: firstKey,
    };
    onSaveWorkflow({ ...selectedWorkflow, mappings: [...selectedWorkflow.mappings, nextMap] });
  };

  const updateMapping = (idx: number, patch: Partial<FieldMapping>) => {
    if (!selectedWorkflow) return;
    const nextMappings = selectedWorkflow.mappings.map((m, i) => (i === idx ? { ...m, ...patch } : m));
    onSaveWorkflow({ ...selectedWorkflow, mappings: nextMappings });
  };

  const removeMapping = (idx: number) => {
    if (!selectedWorkflow) return;
    onSaveWorkflow({
      ...selectedWorkflow,
      mappings: selectedWorkflow.mappings.filter((_, i) => i !== idx),
    });
  };

  const handleImport = () => {
    try {
      setImportError(null);
      const imported = parseImportedWorkflowJson(importJson, importName.trim() || 'Imported ComfyUI Workflow');
      onSaveWorkflow(imported);
      setSelectedId(imported.id);
      setImportJson('');
      setImportName('');
      setShowImport(false);
    } catch (err) {
      setImportError(err instanceof Error ? err.message : 'Invalid JSON workflow');
    }
  };

  const handleExport = async (wf: WorkflowTemplate) => {
    await navigator.clipboard.writeText(JSON.stringify(wf, null, 2));
    setCopiedId(wf.id);
    setTimeout(() => setCopiedId(null), 1800);
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      {/* Left: Workflow List & Toggles */}
      <aside className="lg:col-span-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-4">
        <div className="flex items-center justify-between gap-2">
          <div>
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">Workflows</h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Toggle which templates appear in Studio
            </p>
          </div>
          <button
            type="button"
            onClick={() => setShowImport(true)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500 whitespace-nowrap shrink-0"
          >
            <Upload className="w-3.5 h-3.5" />
            Import JSON
          </button>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800">
          {workflows.map((wf) => {
            const active = wf.id === selectedWorkflow?.id;
            return (
              <div
                key={wf.id}
                onClick={() => setSelectedId(wf.id)}
                className={`py-3 px-2.5 cursor-pointer rounded-lg transition-colors my-1 ${
                  active
                    ? 'bg-indigo-50 dark:bg-indigo-950/50 border border-indigo-200 dark:border-indigo-800'
                    : 'hover:bg-slate-50 dark:hover:bg-slate-800/50 border border-transparent'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold text-slate-900 dark:text-slate-100 truncate">
                    {wf.name}
                  </span>
                  <label
                    className="inline-flex items-center gap-1.5 text-[11px] text-slate-500 shrink-0"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <input
                      type="checkbox"
                      checked={wf.enabledInStudio}
                      onChange={(e) => onSaveWorkflow({ ...wf, enabledInStudio: e.target.checked })}
                      className="accent-indigo-600"
                    />
                    Active
                  </label>
                </div>
                <div className="mt-1 text-[11px] text-slate-500 dark:text-slate-400 font-mono">
                  {wf.mode} · {wf.architecture} · {wf.nodes.length} nodes
                </div>
              </div>
            );
          })}
        </div>
      </aside>

      {/* Right: ComfyChair 4-Mode Workflow Editor */}
      {selectedWorkflow && (
        <section className="lg:col-span-8 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-4 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-slate-200 dark:border-slate-800">
            <div>
              <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                {selectedWorkflow.name}
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">{selectedWorkflow.description}</p>
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => onUseInStudio(selectedWorkflow)}
                className="px-3 py-1.5 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500 whitespace-nowrap shrink-0"
              >
                Open in Studio
              </button>
              <button
                type="button"
                onClick={() => handleExport(selectedWorkflow)}
                className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 whitespace-nowrap shrink-0"
              >
                {copiedId === selectedWorkflow.id ? (
                  <Check className="w-3.5 h-3.5 text-emerald-500" />
                ) : (
                  <Download className="w-3.5 h-3.5" />
                )}
                {copiedId === selectedWorkflow.id ? 'Copied' : 'Export'}
              </button>
              {selectedWorkflow.isCustom && (
                <button
                  type="button"
                  onClick={() => onDeleteWorkflow(selectedWorkflow.id)}
                  className="p-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-rose-500 hover:bg-rose-50 dark:hover:bg-rose-950/30"
                  title="Delete custom workflow"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              )}
            </div>
          </div>

          {/* 4 Editor Mode Tabs from ComfyChair */}
          <div className="flex flex-wrap items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 w-fit">
            {(
              [
                { id: 'graph', label: 'Graph', icon: Network },
                { id: 'values', label: 'Node Values', icon: Sliders },
                { id: 'structure', label: 'Edit Structure', icon: GitBranch },
                { id: 'map', label: 'Map Fields', icon: Link2 },
              ] as const
            ).map((tab) => {
              const Icon = tab.icon;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setEditorMode(tab.id)}
                  className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                    editorMode === tab.id
                      ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-slate-100 shadow-xs'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" />
                  {tab.label}
                </button>
              );
            })}
          </div>

          {/* Mode 1: Read-Only Graph Canvas */}
          {editorMode === 'graph' && (
            <div className="relative overflow-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-4 min-h-[420px]">
              <div className="relative" style={{ width: 1420, height: 520 }}>
                <svg className="absolute inset-0 w-full h-full pointer-events-none">
                  {edges.map((edge, idx) => {
                    const fromNode = selectedWorkflow.nodes.find((n) => n.id === edge.fromId);
                    const toNode = selectedWorkflow.nodes.find((n) => n.id === edge.toId);
                    if (!fromNode || !toNode) return null;
                    const x1 = fromNode.position.x + 210;
                    const y1 = fromNode.position.y + 42;
                    const x2 = toNode.position.x;
                    const y2 = toNode.position.y + 42;
                    const cx = (x1 + x2) / 2;
                    return (
                      <path
                        key={`${edge.fromId}-${edge.toId}-${edge.label}-${idx}`}
                        d={`M ${x1} ${y1} C ${cx} ${y1}, ${cx} ${y2}, ${x2} ${y2}`}
                        fill="none"
                        stroke="rgba(99, 102, 241, 0.45)"
                        strokeWidth={2}
                      />
                    );
                  })}
                </svg>

                {selectedWorkflow.nodes.map((node) => (
                  <div
                    key={node.id}
                    style={{ left: node.position.x, top: node.position.y, width: 210 }}
                    className="absolute rounded-lg border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 shadow-sm overflow-hidden"
                  >
                    <div className="px-2.5 py-1.5 bg-slate-100 dark:bg-slate-800 border-b border-slate-200 dark:border-slate-700 flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold text-slate-900 dark:text-slate-100 truncate">
                        {node.title || node.class_type}
                      </span>
                      <span className="text-[10px] font-mono text-slate-400">#{node.id}</span>
                    </div>
                    <div className="p-2 space-y-1">
                      <div className="text-[10px] font-mono text-indigo-600 dark:text-indigo-400 truncate">
                        {node.class_type}
                      </div>
                      {Object.entries(node.inputs)
                        .slice(0, 4)
                        .map(([k, v]) => (
                          <div key={k} className="flex justify-between gap-2 text-[10px] text-slate-500 dark:text-slate-400">
                            <span className="truncate">{k}</span>
                            <span className="font-mono truncate max-w-[95px]">
                              {Array.isArray(v) ? `← #${v[0]}` : String(v)}
                            </span>
                          </div>
                        ))}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Mode 2: Node Values Inspector */}
          {editorMode === 'values' && (
            <div className="space-y-3 max-h-[540px] overflow-y-auto pr-1">
              {selectedWorkflow.nodes.map((node) => (
                <div
                  key={node.id}
                  className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-3 space-y-2"
                >
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-semibold text-slate-900 dark:text-slate-100">
                      {node.title || node.class_type}
                    </span>
                    <span className="font-mono text-slate-400">
                      Node #{node.id} · {node.class_type}
                    </span>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                    {Object.entries(node.inputs).map(([key, val]) => {
                      const isLink = Array.isArray(val);
                      return (
                        <label key={key} className="space-y-1">
                          <span className="text-[11px] font-mono text-slate-500 dark:text-slate-400 block">
                            {key}
                          </span>
                          {isLink ? (
                            <div className="rounded border border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-900 px-2.5 py-1.5 text-xs font-mono text-indigo-600 dark:text-indigo-400">
                              Linked from Node #{String((val as unknown[])[0])} (slot {String((val as unknown[])[1])})
                            </div>
                          ) : (
                            <input
                              type={typeof val === 'number' ? 'number' : 'text'}
                              value={String(val ?? '')}
                              onChange={(e) => updateNodeInput(node.id, key, e.target.value)}
                              className="w-full rounded border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs font-mono text-slate-900 dark:text-slate-100"
                            />
                          )}
                        </label>
                      );
                    })}
                  </div>
                </div>
              ))}
            </div>
          )}

          {/* Mode 3: Edit Structure (Node Browser + Add/Remove) */}
          {editorMode === 'structure' && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center gap-2 p-3 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950">
                <span className="text-xs font-medium text-slate-700 dark:text-slate-300 mr-1">
                  Add Node:
                </span>
                {NODE_CATALOG.map((item, idx) => (
                  <button
                    key={item.class_type}
                    type="button"
                    onClick={() => addNodeFromCatalog(idx)}
                    className="inline-flex items-center gap-1 px-2.5 py-1 text-xs rounded-md border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:border-indigo-500"
                  >
                    <Plus className="w-3 h-3" />
                    {item.class_type}
                  </button>
                ))}
              </div>

              <div className="divide-y divide-slate-200 dark:divide-slate-800 border border-slate-200 dark:border-slate-800 rounded-lg overflow-hidden">
                {selectedWorkflow.nodes.map((node) => (
                  <div
                    key={node.id}
                    className="flex items-center justify-between gap-3 px-3.5 py-2.5 bg-white dark:bg-slate-900 text-xs"
                  >
                    <div>
                      <span className="font-semibold text-slate-900 dark:text-slate-100">
                        {node.title || node.class_type}
                      </span>
                      <span className="ml-2 font-mono text-slate-400">
                        #{node.id} · {node.class_type}
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => removeNode(node.id)}
                      className="text-rose-500 hover:text-rose-400 inline-flex items-center gap-1"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                      Remove
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Mode 4: Map Fields */}
          {editorMode === 'map' && (
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Bind Studio UI fields to exact ComfyUI node inputs for live compilation.
                </p>
                <button
                  type="button"
                  onClick={addMapping}
                  className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium rounded-md bg-indigo-600 text-white hover:bg-indigo-500"
                >
                  <Plus className="w-3.5 h-3.5" />
                  Add Field Mapping
                </button>
              </div>

              <div className="space-y-2">
                {selectedWorkflow.mappings.map((mapping, idx) => {
                  const targetNode = selectedWorkflow.nodes.find((n) => n.id === mapping.nodeId);
                  const inputKeys = targetNode ? Object.keys(targetNode.inputs) : [mapping.inputKey];
                  return (
                    <div
                      key={`${mapping.studioField}-${idx}`}
                      className="grid grid-cols-1 sm:grid-cols-12 gap-2 items-center p-2.5 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950"
                    >
                      <select
                        value={mapping.studioField}
                        onChange={(e) =>
                          updateMapping(idx, {
                            studioField: e.target.value as FieldMapping['studioField'],
                          })
                        }
                        className="sm:col-span-4 rounded border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs"
                      >
                        {STUDIO_FIELD_OPTIONS.map((opt) => (
                          <option key={opt.value} value={opt.value}>
                            {opt.label}
                          </option>
                        ))}
                      </select>

                      <select
                        value={mapping.nodeId}
                        onChange={(e) => {
                          const node = selectedWorkflow.nodes.find((n) => n.id === e.target.value);
                          const firstKey = node ? Object.keys(node.inputs)[0] || '' : '';
                          updateMapping(idx, { nodeId: e.target.value, inputKey: firstKey });
                        }}
                        className="sm:col-span-4 rounded border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs font-mono"
                      >
                        {selectedWorkflow.nodes.map((n) => (
                          <option key={n.id} value={n.id}>
                            #{n.id} {n.class_type}
                          </option>
                        ))}
                      </select>

                      <select
                        value={mapping.inputKey}
                        onChange={(e) => updateMapping(idx, { inputKey: e.target.value })}
                        className="sm:col-span-3 rounded border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs font-mono"
                      >
                        {inputKeys.map((k) => (
                          <option key={k} value={k}>
                            {k}
                          </option>
                        ))}
                      </select>

                      <button
                        type="button"
                        onClick={() => removeMapping(idx)}
                        className="sm:col-span-1 text-slate-400 hover:text-rose-500 flex justify-center"
                        title="Remove mapping"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </section>
      )}

      {/* Import ComfyUI API JSON Modal */}
      {showImport && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 flex items-center justify-center p-4">
          <div className="w-full max-w-2xl rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                Import ComfyUI API or ComfyCouch Workflow JSON
              </h3>
              <button
                type="button"
                onClick={() => setShowImport(false)}
                className="text-xs text-slate-500 hover:text-slate-300"
              >
                Cancel
              </button>
            </div>
            <input
              type="text"
              value={importName}
              onChange={(e) => setImportName(e.target.value)}
              placeholder="Workflow name (e.g. Custom SDXL ControlNet)"
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 px-3 py-2 text-xs"
            />
            <textarea
              rows={10}
              value={importJson}
              onChange={(e) => setImportJson(e.target.value)}
              placeholder='Paste ComfyUI "Save (API Format)" JSON here...'
              className="w-full rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-3 text-xs font-mono"
            />
            {importError && (
              <div className="flex items-center gap-2 text-xs text-rose-500">
                <AlertCircle className="w-4 h-4 shrink-0" />
                <span>{importError}</span>
              </div>
            )}
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowImport(false)}
                className="px-4 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleImport}
                className="px-4 py-2 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500"
              >
                Import Workflow
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
