import React from 'react';
import {
  X,
  RefreshCw,
  Trash2,
  OctagonX,
  Clock,
  CheckCircle2,
  AlertCircle,
  Loader2,
} from 'lucide-react';
import type { ExecutionBackend, QueueJob } from '../types/studio';

interface QueueDrawerProps {
  isOpen: boolean;
  onClose: () => void;
  jobs: QueueJob[];
  backend: ExecutionBackend;
  onCancelJob: (id: string) => void;
  onClearCompleted: () => void;
  onSyncComfyQueue: () => void;
  onInterruptComfy: () => void;
}

export const QueueDrawer: React.FC<QueueDrawerProps> = ({
  isOpen,
  onClose,
  jobs,
  backend,
  onCancelJob,
  onClearCompleted,
  onSyncComfyQueue,
  onInterruptComfy,
}) => {
  if (!isOpen) return null;

  const runningCount = jobs.filter((j) => j.status === 'running' || j.status === 'pending').length;

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-950/50 backdrop-blur-[1px]">
      <div className="w-full max-w-md h-full bg-white dark:bg-zinc-950 border-l border-slate-200 dark:border-zinc-800 flex flex-col shadow-2xl">
        <div className="px-4 py-3.5 border-b border-slate-200 dark:border-zinc-800 flex items-center justify-between">
          <div>
            <h2 className="text-sm font-semibold text-slate-900 dark:text-zinc-100">
              Execution Queue
            </h2>
            <p className="text-xs text-slate-500 dark:text-zinc-400 tabular-nums">
              {runningCount} active · {jobs.length} total jobs
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1.5 text-slate-500 hover:bg-slate-100 dark:text-zinc-400 dark:hover:bg-zinc-800"
            aria-label="Close queue drawer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="px-4 py-2.5 border-b border-slate-200 dark:border-zinc-800 flex flex-wrap items-center gap-2 bg-slate-50 dark:bg-zinc-900/50">
          {backend === 'comfyui' && (
            <>
              <button
                type="button"
                onClick={onSyncComfyQueue}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 bg-white dark:bg-zinc-900 px-2.5 py-1.5 text-xs font-medium text-slate-700 dark:text-zinc-200 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap"
              >
                <RefreshCw className="w-3.5 h-3.5" />
                Sync Remote
              </button>
              <button
                type="button"
                onClick={onInterruptComfy}
                className="inline-flex items-center gap-1.5 rounded-md border border-rose-200 dark:border-rose-900/60 bg-rose-50 dark:bg-rose-950/30 px-2.5 py-1.5 text-xs font-medium text-rose-700 dark:text-rose-300 hover:bg-rose-100 dark:hover:bg-rose-950/50 whitespace-nowrap"
              >
                <OctagonX className="w-3.5 h-3.5" />
                Interrupt
              </button>
            </>
          )}
          <button
            type="button"
            onClick={onClearCompleted}
            className="ml-auto inline-flex items-center gap-1.5 rounded-md border border-slate-200 dark:border-zinc-700 bg-white dark:bg-zinc-900 px-2.5 py-1.5 text-xs font-medium text-slate-600 dark:text-zinc-300 hover:bg-slate-50 dark:hover:bg-zinc-800 whitespace-nowrap"
          >
            <Trash2 className="w-3.5 h-3.5" />
            Clear Done
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {jobs.length === 0 ? (
            <div className="h-full flex flex-col items-center justify-center text-center py-12 text-xs text-slate-500 dark:text-zinc-400">
              <Clock className="w-7 h-7 text-slate-300 dark:text-zinc-700 mb-2" />
              No jobs queued yet. Generate an image or video in the Studio to track execution progress here.
            </div>
          ) : (
            jobs.map((job) => (
              <div
                key={job.id}
                className="rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 p-3 space-y-2"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5 text-xs font-medium text-slate-900 dark:text-zinc-100">
                      {job.status === 'running' && (
                        <Loader2 className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400 animate-spin shrink-0" />
                      )}
                      {job.status === 'pending' && (
                        <Clock className="w-3.5 h-3.5 text-amber-500 shrink-0" />
                      )}
                      {job.status === 'completed' && (
                        <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                      )}
                      {(job.status === 'failed' || job.status === 'cancelled') && (
                        <AlertCircle className="w-3.5 h-3.5 text-rose-600 dark:text-rose-400 shrink-0" />
                      )}
                      <span className="truncate">{job.workflowName}</span>
                    </div>
                    <div className="text-[11px] text-slate-500 dark:text-zinc-400 mt-0.5">
                      {job.mode.toUpperCase()} · {job.backend === 'comfyui' ? 'ComfyUI' : 'Local Dream'}
                      {job.elapsedMs ? ` · ${(job.elapsedMs / 1000).toFixed(1)}s` : ''}
                    </div>
                  </div>
                  {(job.status === 'running' || job.status === 'pending') && (
                    <button
                      type="button"
                      onClick={() => onCancelJob(job.id)}
                      className="rounded px-2 py-1 text-[11px] font-medium text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/30 whitespace-nowrap"
                    >
                      Cancel
                    </button>
                  )}
                </div>

                {job.positivePrompt && (
                  <p className="text-xs text-slate-600 dark:text-zinc-300 line-clamp-2">
                    {job.positivePrompt}
                  </p>
                )}

                {(job.status === 'running' || job.status === 'pending') && (
                  <div className="space-y-1">
                    <div className="h-1.5 w-full rounded-full bg-slate-100 dark:bg-zinc-800 overflow-hidden">
                      <div
                        className="h-full bg-sky-600 dark:bg-sky-500 transition-all duration-300"
                        style={{ width: `${Math.min(100, Math.max(4, job.progress))}%` }}
                      />
                    </div>
                    <div className="flex justify-between text-[11px] text-slate-500 dark:text-zinc-400 tabular-nums">
                      <span>
                        {job.currentStep && job.totalSteps
                          ? `Step ${job.currentStep} / ${job.totalSteps}`
                          : job.status === 'running'
                          ? 'Executing'
                          : 'Waiting in queue'}
                      </span>
                      <span>{Math.round(job.progress)}%</span>
                    </div>
                  </div>
                )}

                {job.error && (
                  <div className="rounded bg-rose-50 dark:bg-rose-950/30 border border-rose-200 dark:border-rose-900/50 px-2.5 py-1.5 text-[11px] text-rose-700 dark:text-rose-300">
                    {job.error}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
