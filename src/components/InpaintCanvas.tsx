import React, { useEffect, useRef, useState } from 'react';
import { Brush, Eraser, RotateCcw, Trash2, Upload, Eye, FlipHorizontal2 } from 'lucide-react';

interface InpaintCanvasProps {
  sourceImageUrl: string | null;
  maskDataUrl: string | null;
  onSourceChange: (dataUrl: string) => void;
  onMaskChange: (maskDataUrl: string | null) => void;
  onOpenGalleryPicker: () => void;
}

export const InpaintCanvas: React.FC<InpaintCanvasProps> = ({
  sourceImageUrl,
  maskDataUrl,
  onSourceChange,
  onMaskChange,
  onOpenGalleryPicker,
}) => {
  const containerRef = useRef<HTMLDivElement>(null);
  const maskCanvasRef = useRef<HTMLCanvasElement>(null);
  const historyRef = useRef<string[]>([]);

  const [tool, setTool] = useState<'brush' | 'eraser'>('brush');
  const [brushSize, setBrushSize] = useState<number>(36);
  const [maskOpacity, setMaskOpacity] = useState<number>(60);
  const [isDrawing, setIsDrawing] = useState(false);
  const [imageDims, setImageDims] = useState<{ w: number; h: number }>({ w: 768, h: 768 });
  const lastPointRef = useRef<{ x: number; y: number } | null>(null);

  useEffect(() => {
    if (!sourceImageUrl) return;
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      const w = img.naturalWidth || 768;
      const h = img.naturalHeight || 768;
      setImageDims({ w, h });
      const canvas = maskCanvasRef.current;
      if (canvas) {
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.clearRect(0, 0, w, h);
          if (maskDataUrl) {
            const mImg = new Image();
            mImg.onload = () => ctx.drawImage(mImg, 0, 0, w, h);
            mImg.src = maskDataUrl;
          }
        }
      }
    };
    img.src = sourceImageUrl;
  }, [sourceImageUrl]);

  const commitMask = () => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return;
    const data = canvas.toDataURL('image/png');
    historyRef.current = [...historyRef.current.slice(-14), data];
    onMaskChange(data);
  };

  const getCanvasPoint = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return { x: 0, y: 0 };
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) / rect.width) * canvas.width,
      y: ((e.clientY - rect.top) / rect.height) * canvas.height,
    };
  };

  const drawSegment = (from: { x: number; y: number }, to: { x: number; y: number }) => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const scaleRatio = canvas.width / Math.max(1, canvas.getBoundingClientRect().width);
    const scaledBrush = Math.max(4, brushSize * scaleRatio);

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.lineWidth = scaledBrush;
    if (tool === 'eraser') {
      ctx.globalCompositeOperation = 'destination-out';
      ctx.strokeStyle = 'rgba(0,0,0,1)';
    } else {
      ctx.globalCompositeOperation = 'source-over';
      ctx.strokeStyle = '#6366f1';
    }
    ctx.beginPath();
    ctx.moveTo(from.x, from.y);
    ctx.lineTo(to.x, to.y);
    ctx.stroke();
    ctx.restore();
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!sourceImageUrl) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    const pt = getCanvasPoint(e);
    setIsDrawing(true);
    lastPointRef.current = pt;
    drawSegment(pt, { x: pt.x + 0.1, y: pt.y + 0.1 });
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!isDrawing || !lastPointRef.current) return;
    const pt = getCanvasPoint(e);
    drawSegment(lastPointRef.current, pt);
    lastPointRef.current = pt;
  };

  const handlePointerUp = () => {
    if (!isDrawing) return;
    setIsDrawing(false);
    lastPointRef.current = null;
    commitMask();
  };

  const handleClearMask = () => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    historyRef.current = [];
    onMaskChange(null);
  };

  const handleInvertMask = () => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
    const data = imgData.data;
    for (let i = 0; i < data.length; i += 4) {
      const alpha = data[i + 3];
      if (alpha > 20) {
        data[i] = 0;
        data[i + 1] = 0;
        data[i + 2] = 0;
        data[i + 3] = 0;
      } else {
        data[i] = 99;
        data[i + 1] = 102;
        data[i + 2] = 241;
        data[i + 3] = 255;
      }
    }
    ctx.putImageData(imgData, 0, 0);
    commitMask();
  };

  const handleUndo = () => {
    const canvas = maskCanvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const nextHistory = historyRef.current.slice(0, -1);
    historyRef.current = nextHistory;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    const prev = nextHistory[nextHistory.length - 1];
    if (!prev) {
      onMaskChange(null);
      return;
    }
    const img = new Image();
    img.onload = () => {
      ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
      onMaskChange(prev);
    };
    img.src = prev;
  };

  const handleFileUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        onSourceChange(reader.result);
      }
    };
    reader.readAsDataURL(file);
  };

  return (
    <div className="space-y-3">
      {/* Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-2 pb-2 border-b border-slate-200 dark:border-slate-800">
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setTool('brush')}
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              tool === 'brush'
                ? 'bg-indigo-600 text-white'
                : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
            }`}
          >
            <Brush className="w-3.5 h-3.5" />
            Paint Mask
          </button>
          <button
            type="button"
            onClick={() => setTool('eraser')}
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              tool === 'eraser'
                ? 'bg-indigo-600 text-white'
                : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
            }`}
          >
            <Eraser className="w-3.5 h-3.5" />
            Erase
          </button>
          <button
            type="button"
            onClick={handleUndo}
            disabled={!sourceImageUrl}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium rounded-md bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700 disabled:opacity-40 whitespace-nowrap shrink-0"
            title="Undo stroke"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            Undo
          </button>
          <button
            type="button"
            onClick={handleInvertMask}
            disabled={!sourceImageUrl}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium rounded-md bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700 disabled:opacity-40 whitespace-nowrap shrink-0"
          >
            <FlipHorizontal2 className="w-3.5 h-3.5" />
            Invert
          </button>
          <button
            type="button"
            onClick={handleClearMask}
            disabled={!sourceImageUrl}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium rounded-md bg-slate-100 dark:bg-slate-800 text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/40 disabled:opacity-40 whitespace-nowrap shrink-0"
          >
            <Trash2 className="w-3.5 h-3.5" />
            Clear
          </button>
        </div>

        <div className="flex items-center gap-3 text-xs text-slate-600 dark:text-slate-400">
          <label className="flex items-center gap-2 whitespace-nowrap">
            <span>Size</span>
            <input
              type="range"
              min={6}
              max={96}
              value={brushSize}
              onChange={(e) => setBrushSize(Number(e.target.value))}
              className="w-20 accent-indigo-600"
            />
            <span className="font-mono tabular-nums w-8 text-right">{brushSize}px</span>
          </label>
          <label className="flex items-center gap-2 whitespace-nowrap">
            <Eye className="w-3.5 h-3.5" />
            <input
              type="range"
              min={15}
              max={95}
              value={maskOpacity}
              onChange={(e) => setMaskOpacity(Number(e.target.value))}
              className="w-16 accent-indigo-600"
            />
          </label>
        </div>
      </div>

      {/* Canvas Viewport */}
      {!sourceImageUrl ? (
        <div className="flex flex-col items-center justify-center min-h-[340px] rounded-lg border border-dashed border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-slate-950/60 p-6 text-center">
          <p className="text-sm font-medium text-slate-700 dark:text-slate-300 mb-1">
            Load a base image to paint an inpainting mask
          </p>
          <p className="text-xs text-slate-500 dark:text-slate-400 mb-4 max-w-sm">
            Upload a local PNG/JPG or pick an existing creation from your Gallery.
          </p>
          <div className="flex flex-wrap items-center justify-center gap-2">
            <label className="cursor-pointer inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium rounded-lg bg-indigo-600 text-white hover:bg-indigo-500 transition-colors whitespace-nowrap shrink-0">
              <Upload className="w-3.5 h-3.5" />
              Upload Image
              <input type="file" accept="image/*" onChange={handleFileUpload} className="hidden" />
            </label>
            <button
              type="button"
              onClick={onOpenGalleryPicker}
              className="px-4 py-2 text-xs font-medium rounded-lg border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors whitespace-nowrap shrink-0"
            >
              Pick from Gallery
            </button>
          </div>
        </div>
      ) : (
        <div
          ref={containerRef}
          className="relative flex items-center justify-center overflow-hidden rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-950 min-h-[340px] max-h-[500px]"
        >
          <div className="relative inline-block max-w-full max-h-[480px]">
            <img
              src={sourceImageUrl}
              alt="Inpaint base"
              referrerPolicy="no-referrer"
              className="block max-w-full max-h-[480px] object-contain select-none pointer-events-none"
            />
            <canvas
              ref={maskCanvasRef}
              onPointerDown={handlePointerDown}
              onPointerMove={handlePointerMove}
              onPointerUp={handlePointerUp}
              onPointerCancel={handlePointerUp}
              style={{ opacity: maskOpacity / 100 }}
              className="absolute inset-0 w-full h-full cursor-crosshair touch-none"
            />
          </div>
          <div className="absolute bottom-2 right-2 flex items-center gap-2 bg-slate-950/75 text-slate-200 px-2.5 py-1 rounded text-xs font-mono tabular-nums">
            <span>{imageDims.w}×{imageDims.h}</span>
            <span aria-hidden="true">·</span>
            <label className="cursor-pointer hover:text-white underline">
              Replace
              <input type="file" accept="image/*" onChange={handleFileUpload} className="hidden" />
            </label>
          </div>
        </div>
      )}
    </div>
  );
};
