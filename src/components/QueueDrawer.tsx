import React from 'react';
import { X, Trash2, OctagonX, RefreshCw } from 'lucide-react';
import type { ExecutionBackend, QueueJob } from '../types/studio';

interface QueueDrawerProps {
  open: boolean;
  onClose: () => void;
  jobs: QueueJob[];
  backend: ExecutionBackend;
  onCancelJob: (id: string) => void;
  onClearCompleted: () => void;
  onInterruptServer: () => void;
  onRefreshRemoteQueue: () => void;
}

export const QueueDrawer: React.FC<QueueDrawerProps> = ({
  open,
  onClose,
  jobs,
  backend,
  onCancelJob,
  onClearCompleted,
  onInterruptServer,
  onRefreshRemoteQueue,
}) => {
  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/60 flex justify-end">
      <div className="w-full max-w-md h-full bg-white dark:bg-slate-900 border-l border-slate-200 dark:border-slate-800 flex flex-col">
        <div className="flex items-center justify-between px-4 py-3.5 border-b border-slate-200 dark:border-slate-800">
          <div>
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">Execution Queue</h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {jobs.filter((j) => j.status === 'running' || j.status === 'pending').length} active ·{' '}
              {jobs.length} total
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="flex items-center justify-between gap-2 px-4 py-2.5 border-b border-slate-100 dark:border-slate-800 bg-slate-50 dark:bg-slate-950">
          <div className="flex items-center gap-2">
            {backend === 'comfyui' && (
              <>
                <button
                  type="button"
                  onClick={onRefreshRemoteQueue}
                  className="inline-flex items-center gap-1 px-2.5 py-1 text-xs rounded border border-slate-200 dark:border-slate-700"
                >
                  <RefreshCw className="w-3 h-3" />
                  Sync
                </button>
                <button
                  type="button"
                  onClick={onInterruptServer}
                  className="inline-flex items-center gap-1 px-2.5 py-1 text-xs rounded border border-rose-500/40 text-rose-500"
                >
                  <OctagonX className="w-3 h-3" />
                  Interrupt
                </button>
              </>
            )}
          </div>
          <button
            type="button"
            onClick={onClearCompleted}
            className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-800 dark:hover:text-slate-200"
          >
            <Trash2 className="w-3 h-3" />
            Clear Finished
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {jobs.length === 0 ? (
            <div className="text-center py-12 text-xs text-slate-500 dark:text-slate-400">
              Queue is empty. Launch a generation from Studio to inspect progress here.
            </div>
          ) : (
            jobs.map((job) => (
              <div
                key={job.id}
                className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 p-3 space-y-2"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold text-slate-900 dark:text-slate-100 truncate">
                    {job.workflowName}
                  </span>
                  <span
                    className={`text-[11px] font-medium ${
                      job.status === 'completed'
                        ? 'text-emerald-600 dark:text-emerald-400'
                        : job.status === 'failed' || job.status === 'cancelled'
                        ? 'text-rose-600 dark:text-rose-400'
                        : 'text-indigo-600 dark:text-indigo-400'
                    }`}
                  >
                    {job.status}
                  </span>
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400 line-clamp-2">
                  {job.positivePrompt || `${job.mode} pipeline`}
                </p>
                {(job.status === 'running' || job.status === 'pending') && (
                  <div className="space-y-1">
                    <div className="h-1.5 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                      <div
                        className="h-full bg-indigo-600 transition-all"
                        style={{ width: `${job.progress}%` }}
                      />
                    </div>
                    <div className="flex justify-between text-[11px] font-mono tabular-nums text-slate-500">
                      <span>{job.progress}%</span>
                      <button
                        type="button"
                        onClick={() => onCancelJob(job.id)}
                        className="text-rose-500 hover:underline"
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                )}
                {job.error && <p className="text-xs text-rose-500">{job.error}</p>}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
