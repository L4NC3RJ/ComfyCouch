import type { GenerationParams, WorkflowNode, WorkflowTemplate } from '../types/studio';

export function snapToVideoFrameGrid(frames: number, step = 4): number {
  const clamped = Math.max(5, Math.round(frames));
  const n = Math.max(1, Math.round((clamped - 1) / step));
  return n * step + 1;
}

export function compileComfyApiWorkflow(
  template: WorkflowTemplate,
  params: GenerationParams,
  uploadedSourceFilename?: string,
  uploadedMaskFilename?: string
): Record<string, { class_type: string; inputs: Record<string, unknown>; _meta?: { title: string } }> {
  const clonedNodes: Record<string, { class_type: string; inputs: Record<string, unknown>; _meta?: { title: string } }> = {};

  for (const node of template.nodes) {
    clonedNodes[node.id] = {
      class_type: node.class_type,
      inputs: JSON.parse(JSON.stringify(node.inputs)),
      ...(node.title ? { _meta: { title: node.title } } : {}),
    };
  }

  const fieldValues: Record<string, unknown> = {
    positive_prompt: params.positivePrompt,
    negative_prompt: params.negativePrompt,
    seed: params.seed,
    steps: params.steps,
    cfg: params.cfg,
    sampler_name: params.sampler,
    scheduler: params.scheduler,
    width: params.width,
    height: params.height,
    denoise: params.denoise,
    batch_size: params.batchSize,
    ckpt_name: params.checkpointModel,
    unet_name: params.unetModel,
    vae_name: params.vaeModel,
    upscale_model: params.upscaleModel,
    video_length: snapToVideoFrameGrid(params.videoFrames, template.frameGridStep ?? 4),
    fps: params.videoFps,
    source_image: uploadedSourceFilename || 'source.png',
    mask_image: uploadedMaskFilename || 'mask.png',
  };

  for (const mapping of template.mappings) {
    const targetNode = clonedNodes[mapping.nodeId];
    if (targetNode && fieldValues[mapping.studioField] !== undefined) {
      targetNode.inputs[mapping.inputKey] = fieldValues[mapping.studioField];
    }
  }

  // Dynamic LoRA Chain injection (ComfyChair feature: up to 5 LoRAs)
  const activeLoras = params.loras.filter((l) => l.enabled && l.name.trim().length > 0).slice(0, 5);
  if (activeLoras.length > 0 && params.mode !== 'upscale') {
    const modelSourceNode = Object.entries(clonedNodes).find(
      ([, n]) => n.class_type === 'CheckpointLoaderSimple' || n.class_type === 'UNETLoader'
    );
    const clipSourceNode = Object.entries(clonedNodes).find(
      ([, n]) => n.class_type === 'CheckpointLoaderSimple' || n.class_type === 'DualCLIPLoader'
    );

    if (modelSourceNode) {
      let currentModelRef: [string, number] = [modelSourceNode[0], 0];
      let currentClipRef: [string, number] = clipSourceNode
        ? [clipSourceNode[0], clipSourceNode[1].class_type === 'CheckpointLoaderSimple' ? 1 : 0]
        : [modelSourceNode[0], 1];

      activeLoras.forEach((lora, idx) => {
        const loraNodeId = `lora_${idx + 1}`;
        clonedNodes[loraNodeId] = {
          class_type: 'LoraLoader',
          inputs: {
            lora_name: lora.name,
            strength_model: lora.strengthModel,
            strength_clip: lora.strengthClip,
            model: currentModelRef,
            clip: currentClipRef,
          },
          _meta: { title: `LoRA ${idx + 1}: ${lora.name}` },
        };
        currentModelRef = [loraNodeId, 0];
        currentClipRef = [loraNodeId, 1];
      });

      // Rewire KSampler & CLIPTextEncode nodes to final LoRA chain outputs
      for (const node of Object.values(clonedNodes)) {
        if (node.class_type === 'KSampler' && Array.isArray(node.inputs.model)) {
          node.inputs.model = currentModelRef;
        }
        if (node.class_type === 'CLIPTextEncode' && Array.isArray(node.inputs.clip)) {
          node.inputs.clip = currentClipRef;
        }
      }
    }
  }

  return clonedNodes;
}

export function parseImportedWorkflowJson(rawJson: string, fallbackName = 'Imported Workflow'): WorkflowTemplate {
  const parsed = JSON.parse(rawJson) as Record<string, unknown>;

  // Case 1: ComfyCouch / ComfyChair native export
  if (parsed && Array.isArray(parsed.nodes) && typeof parsed.name === 'string' && Array.isArray(parsed.mappings)) {
    return {
      ...(parsed as unknown as WorkflowTemplate),
      id: `wf-import-${Date.now()}`,
      isCustom: true,
      enabledInStudio: true,
    };
  }

  // Case 2: Standard ComfyUI API JSON ({ "3": { class_type, inputs }, ... })
  const nodes: WorkflowNode[] = [];
  const mappings: WorkflowTemplate['mappings'] = [];
  const entries = Object.entries(parsed).filter(
    ([, val]) => val && typeof val === 'object' && 'class_type' in (val as Record<string, unknown>)
  );

  if (entries.length === 0) {
    throw new Error('JSON does not match ComfyUI API workflow format or ComfyCouch template format.');
  }

  entries.forEach(([id, val], index) => {
    const record = val as { class_type: string; inputs?: Record<string, unknown>; _meta?: { title?: string } };
    const col = index % 4;
    const row = Math.floor(index / 4);
    const inputs = record.inputs ?? {};
    nodes.push({
      id,
      class_type: record.class_type,
      title: record._meta?.title || record.class_type,
      position: { x: 40 + col * 280, y: 60 + row * 190 },
      inputs,
    });

    if (record.class_type === 'KSampler') {
      if ('seed' in inputs) mappings.push({ studioField: 'seed', label: 'Seed', nodeId: id, inputKey: 'seed' });
      if ('steps' in inputs) mappings.push({ studioField: 'steps', label: 'Steps', nodeId: id, inputKey: 'steps' });
      if ('cfg' in inputs) mappings.push({ studioField: 'cfg', label: 'CFG', nodeId: id, inputKey: 'cfg' });
      if ('denoise' in inputs) mappings.push({ studioField: 'denoise', label: 'Denoise', nodeId: id, inputKey: 'denoise' });
    }
    if (record.class_type === 'CheckpointLoaderSimple' && 'ckpt_name' in inputs) {
      mappings.push({ studioField: 'ckpt_name', label: 'Checkpoint', nodeId: id, inputKey: 'ckpt_name' });
    }
    if (record.class_type === 'UNETLoader' && 'unet_name' in inputs) {
      mappings.push({ studioField: 'unet_name', label: 'UNET', nodeId: id, inputKey: 'unet_name' });
    }
    if (record.class_type === 'CLIPTextEncode' && 'text' in inputs) {
      const hasPos = mappings.some((m) => m.studioField === 'positive_prompt');
      mappings.push({
        studioField: hasPos ? 'negative_prompt' : 'positive_prompt',
        label: hasPos ? 'Negative Prompt' : 'Positive Prompt',
        nodeId: id,
        inputKey: 'text',
      });
    }
    if (record.class_type === 'EmptyLatentImage') {
      mappings.push({ studioField: 'width', label: 'Width', nodeId: id, inputKey: 'width' });
      mappings.push({ studioField: 'height', label: 'Height', nodeId: id, inputKey: 'height' });
    }
  });

  const hasMask = nodes.some((n) => n.class_type === 'SetLatentNoiseMask');
  const hasLoadImage = nodes.some((n) => n.class_type === 'LoadImage');
  const hasUpscale = nodes.some((n) => n.class_type === 'ImageUpscaleWithModel');
  const hasUnet = nodes.some((n) => n.class_type === 'UNETLoader');

  return {
    id: `wf-import-${Date.now()}`,
    name: fallbackName,
    description: `Imported ComfyUI API workflow (${nodes.length} nodes).`,
    mode: hasUpscale ? 'upscale' : hasMask ? 'inpaint' : hasLoadImage ? 'img2img' : 'txt2img',
    architecture: hasUnet ? 'unet' : 'checkpoint',
    enabledInStudio: true,
    isCustom: true,
    nodes,
    mappings,
  };
}
