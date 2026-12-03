function loadImageElement(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error('Could not load source image onto canvas'));
    img.src = src;
  });
}

function applyUnsharpMask(ctx: CanvasRenderingContext2D, width: number, height: number, amount: number) {
  if (amount <= 0) return;
  const imgData = ctx.getImageData(0, 0, width, height);
  const src = imgData.data;
  const copy = new Uint8ClampedArray(src);
  const factor = Math.min(1.5, Math.max(0.05, amount));

  // 3x3 sharpening kernel
  for (let y = 1; y < height - 1; y++) {
    for (let x = 1; x < width - 1; x++) {
      const idx = (y * width + x) * 4;
      for (let c = 0; c < 3; c++) {
        const center = copy[idx + c] * 5;
        const neighbors =
          copy[((y - 1) * width + x) * 4 + c] +
          copy[((y + 1) * width + x) * 4 + c] +
          copy[(y * width + (x - 1)) * 4 + c] +
          copy[(y * width + (x + 1)) * 4 + c];
        const sharpened = center - neighbors;
        src[idx + c] = Math.max(0, Math.min(255, copy[idx + c] * (1 - factor) + sharpened * factor));
      }
    }
  }
  ctx.putImageData(imgData, 0, 0);
}

export async function runLocalUpscale(
  sourceUrl: string,
  factor: 2 | 4,
  sharpenStrength = 0.35
): Promise<{ dataUrl: string; width: number; height: number }> {
  const img = await loadImageElement(sourceUrl);
  const maxDim = 2560;
  const rawW = img.naturalWidth * factor;
  const rawH = img.naturalHeight * factor;
  const scaleDown = Math.min(1, maxDim / Math.max(rawW, rawH));
  const targetW = Math.round(rawW * scaleDown);
  const targetH = Math.round(rawH * scaleDown);

  const canvas = document.createElement('canvas');
  canvas.width = targetW;
  canvas.height = targetH;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D context unavailable');

  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(img, 0, 0, targetW, targetH);

  applyUnsharpMask(ctx, targetW, targetH, sharpenStrength);

  return {
    dataUrl: canvas.toDataURL('image/png'),
    width: targetW,
    height: targetH,
  };
}

export async function runLocalImg2ImgPreview(
  sourceUrl: string,
  denoise: number,
  prompt: string,
  width: number,
  height: number
): Promise<{ dataUrl: string; width: number; height: number }> {
  const img = await loadImageElement(sourceUrl);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D context unavailable');

  // Cover crop
  const scale = Math.max(width / img.naturalWidth, height / img.naturalHeight);
  const drawW = img.naturalWidth * scale;
  const drawH = img.naturalHeight * scale;
  const dx = (width - drawW) / 2;
  const dy = (height - drawH) / 2;

  ctx.filter = `contrast(${100 + Math.round(denoise * 18)}%) saturate(${100 + Math.round(denoise * 24)}%)`;
  ctx.drawImage(img, dx, dy, drawW, drawH);
  ctx.filter = 'none';

  // Deterministic prompt tint & atmospheric pass for local canvas preview
  const lower = prompt.toLowerCase();
  const warmBias = /warm|sun|amber|gold|tungsten/.test(lower);
  const coolBias = /blue|night|alpine|twilight|indigo|cold/.test(lower);
  if (warmBias || coolBias) {
    ctx.globalAlpha = Math.min(0.28, denoise * 0.35);
    ctx.fillStyle = warmBias ? '#d97706' : '#3b82f6';
    ctx.globalCompositeOperation = 'soft-light';
    ctx.fillRect(0, 0, width, height);
    ctx.globalCompositeOperation = 'source-over';
    ctx.globalAlpha = 1;
  }

  applyUnsharpMask(ctx, width, height, 0.22);

  return { dataUrl: canvas.toDataURL('image/png'), width, height };
}

export async function runLocalInpaintComposite(
  sourceUrl: string,
  maskDataUrl: string,
  denoise: number,
  prompt: string
): Promise<{ dataUrl: string; width: number; height: number }> {
  const [srcImg, maskImg] = await Promise.all([loadImageElement(sourceUrl), loadImageElement(maskDataUrl)]);
  const width = srcImg.naturalWidth;
  const height = srcImg.naturalHeight;

  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D context unavailable');

  ctx.drawImage(srcImg, 0, 0, width, height);

  // Create masked regeneration patch canvas
  const patchCanvas = document.createElement('canvas');
  patchCanvas.width = width;
  patchCanvas.height = height;
  const pCtx = patchCanvas.getContext('2d');
  if (!pCtx) throw new Error('Patch canvas unavailable');

  // Softened fill + prompt tint inside masked area
  pCtx.filter = `blur(${Math.max(2, Math.round(denoise * 10))}px) brightness(${100 + Math.round(denoise * 12)}%)`;
  pCtx.drawImage(srcImg, 0, 0, width, height);
  pCtx.filter = 'none';

  const lower = prompt.toLowerCase();
  const accent = /gold|amber|warm|light/.test(lower)
    ? 'rgba(245, 158, 11, 0.32)'
    : /green|fern|forest|olive/.test(lower)
    ? 'rgba(16, 185, 129, 0.28)'
    : 'rgba(99, 102, 241, 0.25)';

  pCtx.fillStyle = accent;
  pCtx.fillRect(0, 0, width, height);

  // Clip patch to mask alpha
  pCtx.globalCompositeOperation = 'destination-in';
  pCtx.drawImage(maskImg, 0, 0, width, height);

  ctx.drawImage(patchCanvas, 0, 0);

  return { dataUrl: canvas.toDataURL('image/png'), width, height };
}

export function runLocalTxt2ImgSynthesis(
  prompt: string,
  seed: number,
  width: number,
  height: number
): string {
  const canvas = document.createElement('canvas');
  canvas.width = Math.min(1024, width);
  canvas.height = Math.min(1024, height);
  const ctx = canvas.getContext('2d');
  if (!ctx) return '';

  // Deterministic pseudo-random helper from seed
  let s = Math.abs(seed) || 1;
  const nextRand = () => {
    s = (s * 1664525 + 1013904223) % 4294967296;
    return s / 4294967296;
  };

  const lower = prompt.toLowerCase();
  const palette = /warm|amber|gold|sun|concrete/.test(lower)
    ? ['#1c1917', '#78350f', '#d97706', '#fde68a']
    : /forest|fern|botanical|green|sage/.test(lower)
    ? ['#064e3b', '#047857', '#34d399', '#d1fae5']
    : ['#0f172a', '#1e293b', '#4f46e5', '#a5b4fc'];

  const grad = ctx.createLinearGradient(0, 0, canvas.width, canvas.height);
  grad.addColorStop(0, palette[0]);
  grad.addColorStop(0.55, palette[1]);
  grad.addColorStop(1, palette[2]);
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, canvas.width, canvas.height);

  // Sculpted geometric light planes
  for (let i = 0; i < 6; i++) {
    ctx.save();
    ctx.globalAlpha = 0.12 + nextRand() * 0.16;
    ctx.fillStyle = palette[(i % 2) + 2];
    ctx.beginPath();
    const cx = nextRand() * canvas.width;
    const cy = nextRand() * canvas.height;
    const r = (0.18 + nextRand() * 0.35) * Math.min(canvas.width, canvas.height);
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  // Subtle notice indicating local canvas preview mode
  ctx.fillStyle = 'rgba(15, 23, 42, 0.72)';
  ctx.fillRect(24, canvas.height - 76, canvas.width - 48, 52);
  ctx.fillStyle = '#e2e8f0';
  ctx.font = '600 13px sans-serif';
  ctx.fillText('Local Canvas Preview · Connect a ComfyUI server in Servers for full diffusion inference', 40, canvas.height - 45);

  return canvas.toDataURL('image/png');
}
