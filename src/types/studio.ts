export type StudioTab = 'studio' | 'workflows' | 'gallery' | 'models' | 'servers';

export type GenerationMode = 'txt2img' | 'img2img' | 'inpaint' | 'upscale' | 'txt2vid';

export type ArchitectureMode = 'checkpoint' | 'unet';

export type ExecutionBackend = 'local' | 'comfyui';

export interface WorkstationDiagnosis {
  host: string;
  resolvedIp: string | null;
  port: number;
  hostReachable: boolean;
  pingLatencyMs: number | null;
  pingMethod: 'icmp' | 'tcp-probe' | 'dns-fail' | 'none';
  portOpen: boolean;
  comfyConfigured: boolean;
  outcome:
    | 'connected'
    | 'host_only_port_closed'
    | 'port_open_not_comfyui'
    | 'auth_failed'
    | 'host_unreachable'
    | 'invalid_url';
  message: string;
  stats?: ComfySystemStats;
}

export interface ComfyServerProfile {
  id: string;
  name: string;
  url: string;
  authType: 'none' | 'basic' | 'bearer' | 'apikey';
  username?: string;
  password?: string;
  token?: string;
  autoConnect: boolean;
  lastTestedAt?: number;
  status?: 'connected' | 'host_only' | 'unreachable' | 'unknown';
  version?: string;
  lastDiagnosis?: WorkstationDiagnosis;
}

export interface ComfySystemStats {
  system?: {
    os?: string;
    python_version?: string;
    pytorch_version?: string;
    comfyui_version?: string;
    ram_total?: number;
    ram_free?: number;
  };
  devices?: Array<{
    name: string;
    type: string;
    vram_total: number;
    vram_free: number;
  }>;
}

export interface ComfyObjectSummary {
  checkpoints: string[];
  unets: string[];
  vaes: string[];
  clips: string[];
  loras: string[];
  upscalers: string[];
  samplers: string[];
  schedulers: string[];
}

export interface LoRAChainItem {
  id: string;
  name: string;
  strengthModel: number;
  strengthClip: number;
  enabled: boolean;
}

export interface WorkflowNode {
  id: string;
  class_type: string;
  title?: string;
  position: { x: number; y: number };
  inputs: Record<string, unknown>;
}

export interface FieldMapping {
  studioField:
    | 'positive_prompt'
    | 'negative_prompt'
    | 'seed'
    | 'steps'
    | 'cfg'
    | 'sampler_name'
    | 'scheduler'
    | 'width'
    | 'height'
    | 'denoise'
    | 'batch_size'
    | 'ckpt_name'
    | 'unet_name'
    | 'vae_name'
    | 'source_image'
    | 'mask_image'
    | 'upscale_model'
    | 'video_length'
    | 'fps';
  label: string;
  nodeId: string;
  inputKey: string;
}

export interface WorkflowTemplate {
  id: string;
  name: string;
  description: string;
  mode: GenerationMode;
  architecture: ArchitectureMode;
  enabledInStudio: boolean;
  isCustom?: boolean;
  frameGridStep?: number;
  nodes: WorkflowNode[];
  mappings: FieldMapping[];
}

export interface GenerationParams {
  mode: GenerationMode;
  architecture: ArchitectureMode;
  workflowId: string;
  positivePrompt: string;
  negativePrompt: string;
  seed: number;
  lockSeed: boolean;
  steps: number;
  cfg: number;
  sampler: string;
  scheduler: string;
  width: number;
  height: number;
  batchSize: number;
  denoise: number;
  checkpointModel: string;
  unetModel: string;
  vaeModel: string;
  clipModel: string;
  upscaleModel: string;
  upscaleFactor: 2 | 4;
  sharpenStrength: number;
  videoFrames: number;
  videoFps: number;
  loras: LoRAChainItem[];
  sourceImageUrl: string | null;
  maskDataUrl: string | null;
  featherPx: number;
}

export interface TagEntry {
  tag: string;
  category: 'quality' | 'lighting' | 'camera' | 'style' | 'subject' | 'composition';
  usageCount: string;
}

export interface PromptPreset {
  id: string;
  name: string;
  positive: string;
  negative: string;
  tags: string[];
  favorite: boolean;
}

export interface LocalModelProfile {
  id: string;
  name: string;
  family: 'SD 1.5' | 'SDXL' | 'Flux / Z-Image' | 'Upscaler' | 'LoRA';
  accelerator: 'Snapdragon NPU (Hexagon)' | 'MNN CPU/GPU' | 'Browser Canvas' | 'ComfyUI Remote';
  quantization: 'FP16' | 'INT8 NPU' | 'W8A16' | 'FP32';
  filename: string;
  vramEstimateGb: number;
  installed: boolean;
}

export interface QueueJob {
  id: string;
  promptId?: string;
  mode: GenerationMode;
  backend: ExecutionBackend;
  workflowName: string;
  positivePrompt: string;
  status: 'running' | 'pending' | 'completed' | 'failed' | 'cancelled';
  progress: number;
  currentStep?: number;
  totalSteps?: number;
  createdAt: number;
  elapsedMs?: number;
  error?: string;
  resultUrl?: string;
}

export interface GalleryItem {
  id: string;
  imageUrl: string;
  mode: GenerationMode;
  backend: ExecutionBackend;
  prompt: string;
  negativePrompt: string;
  model: string;
  seed: number;
  steps: number;
  cfg: number;
  sampler: string;
  scheduler: string;
  width: number;
  height: number;
  createdAt: number;
  workflowName: string;
}

export interface LocalEngineSettings {
  safetyFilterEnabled: boolean;
  tileSize: 512 | 768 | 1024;
  precision: 'FP16' | 'INT8 NPU' | 'W8A16';
  keepMediaInMemoryOnly: boolean;
  autoRetryHttps: boolean;
}
