package com.example.data

import com.example.model.ArchitectureMode
import com.example.model.AspectPreset
import com.example.model.AuthType
import com.example.model.ComfyServerProfile
import com.example.model.ExecutionBackend
import com.example.model.FieldMapping
import com.example.model.GalleryItem
import com.example.model.GenerationMode
import com.example.model.LocalModelProfile
import com.example.model.NodeCatalogItem
import com.example.model.NodePosition
import com.example.model.PromptPreset
import com.example.model.ServerStatus
import com.example.model.TagEntry
import com.example.model.WorkflowNode
import com.example.model.WorkflowTemplate

object Presets {

    val DEFAULT_SERVERS = listOf(
        ComfyServerProfile(
            id = "srv-local-8188",
            name = "Home Workstation (ComfyUI)",
            url = "http://127.0.0.1:8188",
            authType = AuthType.NONE,
            autoConnect = false,
            status = ServerStatus.UNKNOWN
        )
    )

    val TAG_DICTIONARY = listOf(
        TagEntry("masterpiece", "quality", "2.4M"),
        TagEntry("best quality", "quality", "2.1M"),
        TagEntry("ultra detailed", "quality", "980K"),
        TagEntry("photorealistic", "style", "1.3M"),
        TagEntry("editorial photography", "style", "410K"),
        TagEntry("architectural digest", "style", "280K"),
        TagEntry("brutalist concrete", "subject", "190K"),
        TagEntry("natural window light", "lighting", "620K"),
        TagEntry("golden hour", "lighting", "890K"),
        TagEntry("volumetric lighting", "lighting", "740K"),
        TagEntry("rim lighting", "lighting", "510K"),
        TagEntry("chiaroscuro", "lighting", "230K"),
        TagEntry("blue hour twilight", "lighting", "310K"),
        TagEntry("tungsten interior glow", "lighting", "145K"),
        TagEntry("shallow depth of field", "camera", "870K"),
        TagEntry("35mm lens", "camera", "640K"),
        TagEntry("85mm portrait lens", "camera", "530K"),
        TagEntry("macro lens", "camera", "470K"),
        TagEntry("wide-angle landscape", "camera", "390K"),
        TagEntry("film grain", "camera", "420K"),
        TagEntry("f/1.8 bokeh", "camera", "350K"),
        TagEntry("rule of thirds", "composition", "295K"),
        TagEntry("symmetrical framing", "composition", "260K"),
        TagEntry("low angle shot", "composition", "490K"),
        TagEntry("isometric view", "composition", "320K"),
        TagEntry("matte ceramic texture", "subject", "110K"),
        TagEntry("travertine stone", "subject", "95K"),
        TagEntry("botanical terrarium", "subject", "130K"),
        TagEntry("bioluminescent flora", "subject", "175K"),
        TagEntry("snowy granite ridge", "subject", "120K"),
        TagEntry("celadon glaze", "style", "65K"),
        TagEntry("studio still life", "style", "220K"),
        TagEntry("crisp geometric shadows", "lighting", "180K"),
        TagEntry("soft diffused light", "lighting", "560K"),
        TagEntry("hyper-detailed textures", "quality", "450K"),
        TagEntry("8k uhd", "quality", "1.1M"),
        TagEntry("anamorphic flare", "camera", "205K"),
        TagEntry("monochrome ink wash", "style", "165K"),
        TagEntry("cel shaded anime", "style", "720K"),
        TagEntry("cinematic color grading", "style", "680K")
    )

    val DEFAULT_PROMPT_PRESETS = listOf(
        PromptPreset(
            id = "preset-atrium",
            name = "Brutalist Concrete Atrium",
            positive = "(masterpiece:1.2), minimalist brutalist concrete architectural atrium, warm afternoon sunlight streaming through clerestory windows, indoor olive tree, crisp geometric shadows, 35mm lens, editorial photography",
            negative = "clutter, plastic texture, oversaturated, watermark, blurry, distorted geometry",
            tags = listOf("architecture", "sunlight", "editorial"),
            favorite = true
        ),
        PromptPreset(
            id = "preset-terrarium",
            name = "Amber Terrarium Macro",
            positive = "macro studio photograph, brass and borosilicate glass botanical terrarium, delicate ferns, warm amber mineral crystals on dark slate, soft diffused rim lighting, shallow depth of field",
            negative = "cgi render, harsh flash, noisy background, low contrast, text",
            tags = listOf("macro", "botanical", "studio"),
            favorite = true
        ),
        PromptPreset(
            id = "preset-observatory",
            name = "Alpine Blue-Hour Observatory",
            positive = "modern architectural alpine observatory perched on snowy granite ridge, blue hour twilight, warm interior tungsten glow, crisp stars, wide-angle landscape photography",
            negative = "foggy, blown highlights, cartoon, compression artifacts",
            tags = listOf("landscape", "twilight", "architecture"),
            favorite = false
        )
    )

    fun initialGallery(now: Long = System.currentTimeMillis()): List<GalleryItem> = listOf(
        GalleryItem(
            id = "gal-1",
            imageUri = "drawable://sample_architectural_atrium",
            mode = GenerationMode.TXT2IMG,
            backend = ExecutionBackend.LOCAL,
            prompt = "Minimalist brutalist concrete architectural atrium with warm afternoon sunlight streaming through high clerestory windows, single sculpted indoor olive tree, crisp geometric shadows, 35mm lens",
            negativePrompt = "clutter, oversaturated, blurry, distorted geometry",
            model = "juggernautXL_v9Rdphoto2.safetensors",
            seed = 48291034L,
            steps = 28,
            cfg = 6.5f,
            sampler = "dpmpp_2m",
            scheduler = "karras",
            width = 1024,
            height = 1024,
            createdAt = now - 1000L * 60 * 95,
            workflowName = "SDXL Base (Checkpoint)"
        ),
        GalleryItem(
            id = "gal-2",
            imageUri = "drawable://sample_cyber_botanica",
            mode = GenerationMode.IMG2IMG,
            backend = ExecutionBackend.LOCAL,
            prompt = "Macro studio photograph of intricate brass and borosilicate glass botanical terrarium holding delicate ferns and warm amber mineral crystals on dark slate, soft rim lighting",
            negativePrompt = "plastic, harsh flash, noise, text",
            model = "flux1-dev-fp8.safetensors",
            seed = 91028475L,
            steps = 24,
            cfg = 3.5f,
            sampler = "euler",
            scheduler = "simple",
            width = 1152,
            height = 896,
            createdAt = now - 1000L * 60 * 65,
            workflowName = "Flux / Z-Image UNET"
        ),
        GalleryItem(
            id = "gal-3",
            imageUri = "drawable://sample_alpine_observatory",
            mode = GenerationMode.TXT2IMG,
            backend = ExecutionBackend.LOCAL,
            prompt = "Modern architectural alpine observatory perched on a snowy granite ridge at blue-hour twilight, warm interior tungsten glow against crisp deep indigo night sky, wide-angle landscape",
            negativePrompt = "foggy, blown highlights, cartoon",
            model = "sd_xl_base_1.0.safetensors",
            seed = 17394812L,
            steps = 30,
            cfg = 7.0f,
            sampler = "dpmpp_2m",
            scheduler = "karras",
            width = 1344,
            height = 768,
            createdAt = now - 1000L * 60 * 35,
            workflowName = "SDXL Base (Checkpoint)"
        ),
        GalleryItem(
            id = "gal-4",
            imageUri = "drawable://sample_ceramic_vessel",
            mode = GenerationMode.UPSCALE,
            backend = ExecutionBackend.LOCAL,
            prompt = "Hand-thrown matte stoneware ceramic vessel with subtle sage celadon glaze resting on a clean travertine plinth, soft directional window light, museum catalog still life",
            negativePrompt = "watermark, glossy plastic, lowres",
            model = "4x_UltraSharpV2_Lite.pth",
            seed = 55019283L,
            steps = 20,
            cfg = 6.0f,
            sampler = "euler_ancestral",
            scheduler = "normal",
            width = 896,
            height = 1152,
            createdAt = now - 1000L * 60 * 12,
            workflowName = "Real-ESRGAN / UltraSharp Upscaler"
        )
    )

    val DEFAULT_LOCAL_MODELS = listOf(
        LocalModelProfile(
            id = "mdl-sd15-npu",
            name = "DreamShaper 8 (SD 1.5)",
            family = "SD 1.5",
            accelerator = "Snapdragon NPU (Hexagon)",
            quantization = "INT8 NPU",
            filename = "dreamshaper_8_qnn_v68.bin",
            vramEstimateGb = 2.1,
            installed = true
        ),
        LocalModelProfile(
            id = "mdl-sdxl-dmd2",
            name = "Juggernaut XL + DMD2 Turbo",
            family = "SDXL",
            accelerator = "Snapdragon NPU (Hexagon)",
            quantization = "W8A16",
            filename = "juggernautXL_dmd2_sdxl.mnn",
            vramEstimateGb = 5.8,
            installed = true
        ),
        LocalModelProfile(
            id = "mdl-zimage-turbo",
            name = "Z-Image Turbo (UNET)",
            family = "Flux / Z-Image",
            accelerator = "ComfyUI Remote",
            quantization = "FP16",
            filename = "z_image_turbo_bf16.safetensors",
            vramEstimateGb = 11.4,
            installed = true
        ),
        LocalModelProfile(
            id = "mdl-realesrgan-anime",
            name = "Real-ESRGAN x4plus Anime 6B",
            family = "Upscaler",
            accelerator = "On-Device Canvas",
            quantization = "FP16",
            filename = "RealESRGAN_x4plus_anime_6B.pth",
            vramEstimateGb = 0.4,
            installed = true
        ),
        LocalModelProfile(
            id = "mdl-ultrasharp-v2",
            name = "4x UltraSharpV2 Lite",
            family = "Upscaler",
            accelerator = "On-Device Canvas",
            quantization = "FP16",
            filename = "4x_UltraSharpV2_Lite.pth",
            vramEstimateGb = 0.5,
            installed = true
        ),
        LocalModelProfile(
            id = "mdl-lora-detail",
            name = "Add More Details (SDXL/1.5 LoRA)",
            family = "LoRA",
            accelerator = "ComfyUI Remote",
            quantization = "FP16",
            filename = "add_more_details.safetensors",
            vramEstimateGb = 0.2,
            installed = true
        )
    )

    val DEFAULT_WORKFLOWS = listOf(
        WorkflowTemplate(
            id = "wf-sdxl-txt2img",
            name = "SDXL Base (Checkpoint)",
            description = "Standard CheckpointLoaderSimple -> CLIPTextEncode -> KSampler -> VAEDecode -> SaveImage pipeline.",
            mode = GenerationMode.TXT2IMG,
            architecture = ArchitectureMode.CHECKPOINT,
            enabledInStudio = true,
            nodes = listOf(
                WorkflowNode("4", "CheckpointLoaderSimple", "Load Checkpoint", NodePosition(40f, 120f), mapOf("ckpt_name" to "sd_xl_base_1.0.safetensors")),
                WorkflowNode("6", "CLIPTextEncode", "Positive Prompt", NodePosition(310f, 60f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode("7", "CLIPTextEncode", "Negative Prompt", NodePosition(310f, 210f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode("5", "EmptyLatentImage", "Latent Dimensions", NodePosition(310f, 360f), mapOf("width" to 1024, "height" to 1024, "batch_size" to 1)),
                WorkflowNode(
                    "3", "KSampler", "KSampler", NodePosition(600f, 140f),
                    mapOf(
                        "seed" to 48291034, "steps" to 28, "cfg" to 6.5, "sampler_name" to "dpmpp_2m",
                        "scheduler" to "karras", "denoise" to 1.0,
                        "model" to listOf("4", 0), "positive" to listOf("6", 0), "negative" to listOf("7", 0), "latent_image" to listOf("5", 0)
                    )
                ),
                WorkflowNode("8", "VAEDecode", "VAE Decode", NodePosition(880f, 140f), mapOf("samples" to listOf("3", 0), "vae" to listOf("4", 2))),
                WorkflowNode("9", "SaveImage", "Save Output", NodePosition(1120f, 140f), mapOf("filename_prefix" to "ComfyCouch", "images" to listOf("8", 0)))
            ),
            mappings = listOf(
                FieldMapping("ckpt_name", "Checkpoint Model", "4", "ckpt_name"),
                FieldMapping("positive_prompt", "Positive Prompt", "6", "text"),
                FieldMapping("negative_prompt", "Negative Prompt", "7", "text"),
                FieldMapping("width", "Image Width", "5", "width"),
                FieldMapping("height", "Image Height", "5", "height"),
                FieldMapping("batch_size", "Batch Size", "5", "batch_size"),
                FieldMapping("seed", "Seed", "3", "seed"),
                FieldMapping("steps", "Steps", "3", "steps"),
                FieldMapping("cfg", "CFG Scale", "3", "cfg"),
                FieldMapping("sampler_name", "Sampler", "3", "sampler_name"),
                FieldMapping("scheduler", "Scheduler", "3", "scheduler")
            )
        ),
        WorkflowTemplate(
            id = "wf-flux-unet",
            name = "Flux / Z-Image UNET",
            description = "Modern separate UNETLoader + DualCLIPLoader + VAELoader diffusion workflow.",
            mode = GenerationMode.TXT2IMG,
            architecture = ArchitectureMode.UNET,
            enabledInStudio = true,
            nodes = listOf(
                WorkflowNode("10", "UNETLoader", "Load UNET", NodePosition(40f, 60f), mapOf("unet_name" to "flux1-dev-fp8.safetensors", "weight_dtype" to "fp8_e4m3fn")),
                WorkflowNode("11", "DualCLIPLoader", "Dual CLIP", NodePosition(40f, 200f), mapOf("clip_name1" to "t5xxl_fp8_e4m3fn.safetensors", "clip_name2" to "clip_l.safetensors", "type" to "flux")),
                WorkflowNode("12", "VAELoader", "Load VAE", NodePosition(40f, 350f), mapOf("vae_name" to "ae.safetensors")),
                WorkflowNode("6", "CLIPTextEncode", "Positive Prompt", NodePosition(320f, 120f), mapOf("text" to "", "clip" to listOf("11", 0))),
                WorkflowNode("7", "CLIPTextEncode", "Negative Prompt", NodePosition(320f, 250f), mapOf("text" to "", "clip" to listOf("11", 0))),
                WorkflowNode("5", "EmptyLatentImage", "Latent Dimensions", NodePosition(320f, 380f), mapOf("width" to 1024, "height" to 1024, "batch_size" to 1)),
                WorkflowNode(
                    "3", "KSampler", "KSampler", NodePosition(610f, 150f),
                    mapOf(
                        "seed" to 91028475, "steps" to 20, "cfg" to 3.5, "sampler_name" to "euler",
                        "scheduler" to "simple", "denoise" to 1.0,
                        "model" to listOf("10", 0), "positive" to listOf("6", 0), "negative" to listOf("7", 0), "latent_image" to listOf("5", 0)
                    )
                ),
                WorkflowNode("8", "VAEDecode", "VAE Decode", NodePosition(890f, 150f), mapOf("samples" to listOf("3", 0), "vae" to listOf("12", 0))),
                WorkflowNode("9", "SaveImage", "Save Output", NodePosition(1120f, 150f), mapOf("filename_prefix" to "ComfyCouch_UNET", "images" to listOf("8", 0)))
            ),
            mappings = listOf(
                FieldMapping("unet_name", "UNET Model", "10", "unet_name"),
                FieldMapping("vae_name", "VAE Model", "12", "vae_name"),
                FieldMapping("positive_prompt", "Positive Prompt", "6", "text"),
                FieldMapping("negative_prompt", "Negative Prompt", "7", "text"),
                FieldMapping("width", "Width", "5", "width"),
                FieldMapping("height", "Height", "5", "height"),
                FieldMapping("seed", "Seed", "3", "seed"),
                FieldMapping("steps", "Steps", "3", "steps"),
                FieldMapping("cfg", "CFG Scale", "3", "cfg"),
                FieldMapping("sampler_name", "Sampler", "3", "sampler_name"),
                FieldMapping("scheduler", "Scheduler", "3", "scheduler")
            )
        ),
        WorkflowTemplate(
            id = "wf-img2img",
            name = "Img2Img Transformation",
            description = "Encodes a source image via VAEEncode and transforms it at configurable denoise strength.",
            mode = GenerationMode.IMG2IMG,
            architecture = ArchitectureMode.CHECKPOINT,
            enabledInStudio = true,
            nodes = listOf(
                WorkflowNode("4", "CheckpointLoaderSimple", "Load Checkpoint", NodePosition(40f, 80f), mapOf("ckpt_name" to "sd_xl_base_1.0.safetensors")),
                WorkflowNode("14", "LoadImage", "Source Image", NodePosition(40f, 260f), mapOf("image" to "source.png")),
                WorkflowNode("15", "VAEEncode", "VAE Encode", NodePosition(320f, 280f), mapOf("pixels" to listOf("14", 0), "vae" to listOf("4", 2))),
                WorkflowNode("6", "CLIPTextEncode", "Positive Prompt", NodePosition(320f, 60f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode("7", "CLIPTextEncode", "Negative Prompt", NodePosition(320f, 170f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode(
                    "3", "KSampler", "KSampler", NodePosition(610f, 150f),
                    mapOf(
                        "seed" to 123456, "steps" to 24, "cfg" to 6.5, "sampler_name" to "dpmpp_2m",
                        "scheduler" to "karras", "denoise" to 0.65,
                        "model" to listOf("4", 0), "positive" to listOf("6", 0), "negative" to listOf("7", 0), "latent_image" to listOf("15", 0)
                    )
                ),
                WorkflowNode("8", "VAEDecode", "VAE Decode", NodePosition(880f, 150f), mapOf("samples" to listOf("3", 0), "vae" to listOf("4", 2))),
                WorkflowNode("9", "SaveImage", "Save Output", NodePosition(1120f, 150f), mapOf("filename_prefix" to "ComfyCouch_Img2Img", "images" to listOf("8", 0)))
            ),
            mappings = listOf(
                FieldMapping("ckpt_name", "Checkpoint Model", "4", "ckpt_name"),
                FieldMapping("source_image", "Source Image", "14", "image"),
                FieldMapping("positive_prompt", "Positive Prompt", "6", "text"),
                FieldMapping("negative_prompt", "Negative Prompt", "7", "text"),
                FieldMapping("denoise", "Denoise Strength", "3", "denoise"),
                FieldMapping("seed", "Seed", "3", "seed"),
                FieldMapping("steps", "Steps", "3", "steps"),
                FieldMapping("cfg", "CFG Scale", "3", "cfg")
            )
        ),
        WorkflowTemplate(
            id = "wf-inpaint",
            name = "Masked Inpainting (SetLatentNoiseMask)",
            description = "Applies painted mask from Local Dream canvas to SetLatentNoiseMask before sampling.",
            mode = GenerationMode.INPAINT,
            architecture = ArchitectureMode.CHECKPOINT,
            enabledInStudio = true,
            nodes = listOf(
                WorkflowNode("4", "CheckpointLoaderSimple", "Load Checkpoint", NodePosition(40f, 80f), mapOf("ckpt_name" to "sd_xl_base_1.0.safetensors")),
                WorkflowNode("14", "LoadImage", "Base Image", NodePosition(40f, 240f), mapOf("image" to "source.png")),
                WorkflowNode("16", "LoadImage", "Mask Image", NodePosition(40f, 390f), mapOf("image" to "mask.png")),
                WorkflowNode("15", "VAEEncode", "VAE Encode", NodePosition(310f, 260f), mapOf("pixels" to listOf("14", 0), "vae" to listOf("4", 2))),
                WorkflowNode("17", "SetLatentNoiseMask", "Apply Inpaint Mask", NodePosition(520f, 310f), mapOf("samples" to listOf("15", 0), "mask" to listOf("16", 1))),
                WorkflowNode("6", "CLIPTextEncode", "Positive Prompt", NodePosition(310f, 60f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode("7", "CLIPTextEncode", "Negative Prompt", NodePosition(310f, 160f), mapOf("text" to "", "clip" to listOf("4", 1))),
                WorkflowNode(
                    "3", "KSampler", "KSampler", NodePosition(760f, 150f),
                    mapOf(
                        "seed" to 7829104, "steps" to 26, "cfg" to 7.0, "sampler_name" to "dpmpp_2m",
                        "scheduler" to "karras", "denoise" to 0.78,
                        "model" to listOf("4", 0), "positive" to listOf("6", 0), "negative" to listOf("7", 0), "latent_image" to listOf("17", 0)
                    )
                ),
                WorkflowNode("8", "VAEDecode", "VAE Decode", NodePosition(1000f, 150f), mapOf("samples" to listOf("3", 0), "vae" to listOf("4", 2))),
                WorkflowNode("9", "SaveImage", "Save Output", NodePosition(1220f, 150f), mapOf("filename_prefix" to "ComfyCouch_Inpaint", "images" to listOf("8", 0)))
            ),
            mappings = listOf(
                FieldMapping("ckpt_name", "Checkpoint Model", "4", "ckpt_name"),
                FieldMapping("source_image", "Base Image", "14", "image"),
                FieldMapping("mask_image", "Mask Image", "16", "image"),
                FieldMapping("positive_prompt", "Positive Prompt", "6", "text"),
                FieldMapping("negative_prompt", "Negative Prompt", "7", "text"),
                FieldMapping("denoise", "Inpaint Strength", "3", "denoise"),
                FieldMapping("seed", "Seed", "3", "seed")
            )
        ),
        WorkflowTemplate(
            id = "wf-upscale",
            name = "Real-ESRGAN / UltraSharp Upscaler",
            description = "Prompt-free neural image upscaling via UpscaleModelLoader + ImageUpscaleWithModel.",
            mode = GenerationMode.UPSCALE,
            architecture = ArchitectureMode.CHECKPOINT,
            enabledInStudio = true,
            nodes = listOf(
                WorkflowNode("14", "LoadImage", "Input Image", NodePosition(60f, 100f), mapOf("image" to "source.png")),
                WorkflowNode("18", "UpscaleModelLoader", "Load Upscaler", NodePosition(60f, 260f), mapOf("model_name" to "4x_UltraSharpV2_Lite.pth")),
                WorkflowNode("19", "ImageUpscaleWithModel", "Upscale Image", NodePosition(380f, 160f), mapOf("upscale_model" to listOf("18", 0), "image" to listOf("14", 0))),
                WorkflowNode("9", "SaveImage", "Save Upscaled", NodePosition(700f, 160f), mapOf("filename_prefix" to "ComfyCouch_Upscale", "images" to listOf("19", 0)))
            ),
            mappings = listOf(
                FieldMapping("source_image", "Input Image", "14", "image"),
                FieldMapping("upscale_model", "Upscale Model", "18", "model_name")
            )
        ),
        WorkflowTemplate(
            id = "wf-wan-txt2vid",
            name = "Wan 2.2 Text-to-Video (4n+1)",
            description = "ComfyChair video workflow enforcing 4n+1 frame grid constraints.",
            mode = GenerationMode.TXT2VID,
            architecture = ArchitectureMode.UNET,
            enabledInStudio = true,
            frameGridStep = 4,
            nodes = listOf(
                WorkflowNode("10", "UNETLoader", "Wan 2.2 UNET", NodePosition(40f, 80f), mapOf("unet_name" to "wan2.2_t2v_14B_fp8.safetensors", "weight_dtype" to "fp8_e4m3fn")),
                WorkflowNode("6", "CLIPTextEncode", "Video Prompt", NodePosition(310f, 80f), mapOf("text" to "", "clip" to listOf("11", 0))),
                WorkflowNode("20", "EmptyHunyuanLatentVideo", "Video Latent (4n+1)", NodePosition(310f, 230f), mapOf("width" to 832, "height" to 480, "length" to 49, "batch_size" to 1)),
                WorkflowNode(
                    "3", "KSampler", "Video Sampler", NodePosition(610f, 140f),
                    mapOf(
                        "seed" to 339102, "steps" to 20, "cfg" to 5.0, "sampler_name" to "uni_pc",
                        "scheduler" to "simple", "denoise" to 1.0,
                        "model" to listOf("10", 0), "positive" to listOf("6", 0), "negative" to listOf("6", 0), "latent_image" to listOf("20", 0)
                    )
                ),
                WorkflowNode("9", "SaveAnimatedWEBP", "Save Video", NodePosition(920f, 140f), mapOf("filename_prefix" to "ComfyCouch_Vid", "fps" to 16, "images" to listOf("3", 0)))
            ),
            mappings = listOf(
                FieldMapping("unet_name", "Video UNET", "10", "unet_name"),
                FieldMapping("positive_prompt", "Video Prompt", "6", "text"),
                FieldMapping("width", "Video Width", "20", "width"),
                FieldMapping("height", "Video Height", "20", "height"),
                FieldMapping("video_length", "Frame Count (4n+1)", "20", "length"),
                FieldMapping("fps", "FPS", "9", "fps"),
                FieldMapping("seed", "Seed", "3", "seed"),
                FieldMapping("steps", "Steps", "3", "steps")
            )
        )
    )

    val NODE_CATALOG = listOf(
        NodeCatalogItem("CheckpointLoaderSimple", "Load Checkpoint", mapOf("ckpt_name" to "sd_xl_base_1.0.safetensors")),
        NodeCatalogItem("UNETLoader", "Load UNET", mapOf("unet_name" to "flux1-dev-fp8.safetensors", "weight_dtype" to "fp8_e4m3fn")),
        NodeCatalogItem("CLIPTextEncode", "CLIP Text Encode", mapOf("text" to "", "clip" to listOf("4", 1))),
        NodeCatalogItem("LoraLoader", "Load LoRA", mapOf("lora_name" to "add_more_details.safetensors", "strength_model" to 0.75, "strength_clip" to 0.75, "model" to listOf("4", 0), "clip" to listOf("4", 1))),
        NodeCatalogItem("KSampler", "KSampler", mapOf("seed" to 42, "steps" to 25, "cfg" to 7.0, "sampler_name" to "dpmpp_2m", "scheduler" to "karras", "denoise" to 1.0)),
        NodeCatalogItem("EmptyLatentImage", "Empty Latent Image", mapOf("width" to 1024, "height" to 1024, "batch_size" to 1)),
        NodeCatalogItem("LoadImage", "Load Image", mapOf("image" to "source.png")),
        NodeCatalogItem("SetLatentNoiseMask", "Set Latent Noise Mask", mapOf("samples" to listOf("15", 0), "mask" to listOf("16", 1))),
        NodeCatalogItem("UpscaleModelLoader", "Upscale Model Loader", mapOf("model_name" to "4x_UltraSharpV2_Lite.pth")),
        NodeCatalogItem("ImageUpscaleWithModel", "Upscale Image (Model)", mapOf("upscale_model" to listOf("18", 0), "image" to listOf("14", 0))),
        NodeCatalogItem("VAEDecode", "VAE Decode", mapOf("samples" to listOf("3", 0), "vae" to listOf("4", 2))),
        NodeCatalogItem("SaveImage", "Save Image", mapOf("filename_prefix" to "ComfyCouch", "images" to listOf("8", 0)))
    )

    val SAMPLER_OPTIONS = listOf(
        "euler",
        "euler_ancestral",
        "dpmpp_2m",
        "dpmpp_2m_sde",
        "dpmpp_sde",
        "uni_pc",
        "lcm",
        "ddim"
    )

    val SCHEDULER_OPTIONS = listOf(
        "normal",
        "karras",
        "exponential",
        "sgm_uniform",
        "simple",
        "ddim_uniform"
    )

    val ASPECT_PRESETS = listOf(
        AspectPreset("1:1 (1024)", 1024, 1024),
        AspectPreset("4:3 (1152×896)", 1152, 896),
        AspectPreset("3:4 (896×1152)", 896, 1152),
        AspectPreset("16:9 (1344×768)", 1344, 768),
        AspectPreset("9:16 (768×1344)", 768, 1344),
        AspectPreset("SD 1.5 (512×512)", 512, 512)
    )

    val STUDIO_FIELD_OPTIONS = listOf(
        "positive_prompt" to "Positive Prompt",
        "negative_prompt" to "Negative Prompt",
        "seed" to "Seed",
        "steps" to "Steps",
        "cfg" to "CFG Scale",
        "sampler_name" to "Sampler",
        "scheduler" to "Scheduler",
        "width" to "Width",
        "height" to "Height",
        "denoise" to "Denoise",
        "ckpt_name" to "Checkpoint Model",
        "unet_name" to "UNET Model",
        "vae_name" to "VAE Model",
        "source_image" to "Source Image",
        "mask_image" to "Mask Image",
        "upscale_model" to "Upscale Model",
        "video_length" to "Video Length (4n+1)",
        "fps" to "Video FPS"
    )
}
