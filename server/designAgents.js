"use strict";

const crypto = require("node:crypto");

const DESIGN_AGENT_DEFS = Object.freeze([
  {
    id: "designer_agent",
    name: "Designer Agent",
    urduLabel: "ڈیزائنر ایجنٹ",
    role: "Lead Visual & Asset Designer",
    goal: "Create crisp images, posters, banners, and room visual concepts ready to generate or copy.",
    backstory: "Senior visual designer specializing in mobile live audio-video room aesthetics and bold high-contrast graphics.",
    keywords: ["image", "photo", "poster", "banner", "thumbnail", "logo", "background", "design", "visual", "تصویر", "ڈیزائن", "پوسٹر", "لوگو", "بیک گراؤنڈ"]
  },
  {
    id: "gift_agent",
    name: "Gift Agent",
    urduLabel: "گفٹ ایجنٹ",
    role: "Live Room Virtual Gift & VFX Architect",
    goal: "Design engaging live room gifts with coin tiers, particle bursts, sound cues, and asset prompts.",
    backstory: "Expert in interactive livestream economies creating memorable animated gifts for up to 50-user voice/video rooms.",
    keywords: ["gift", "rose", "crown", "coin", "diamond", "firework", "car", "lion", "گفٹ", "تحفہ", "تاج", "پھول", "ایفیکٹ"]
  },
  {
    id: "frame_agent",
    name: "Frame Agent",
    urduLabel: "فریم ایجنٹ",
    role: "Profile Frame & Avatar Border Artist",
    goal: "Craft profile avatar frames, animated ring borders, neon gradients, and rarity specifications.",
    backstory: "Specialist in luxury VIP avatar rings, metallic rims, and clean circular masking for mobile profiles.",
    keywords: ["frame", "border", "avatar", "ring", "profile frame", "dp frame", "فریم", "بارڈر", "پروفائل فریم"]
  },
  {
    id: "entry_agent",
    name: "Entry Agent",
    urduLabel: "انٹری ایجنٹ",
    role: "Room Entrance Effect & Animation Choreographer",
    goal: "Design room entry banners, entrance particle timelines, VIP seat highlights, and audio cues.",
    backstory: "Motion director focused on dramatic 2-3 second entrance animations that run smoothly on Android devices.",
    keywords: ["entry", "entrance", "welcome", "join", "intro", "animation", "انٹری", "داخل", "اینیمیشن", "آمد"]
  }
]);

const DESIGN_AGENT_MAP = new Map(DESIGN_AGENT_DEFS.map((d) => [d.id, d]));

function detectRequestedDesignAgents(prompt, explicitAgents = null) {
  if (Array.isArray(explicitAgents) && explicitAgents.length > 0) {
    const valid = explicitAgents
      .map((id) => String(id || "").trim().toLowerCase())
      .filter((id) => DESIGN_AGENT_MAP.has(id));
    if (valid.length > 0) return Array.from(new Set(valid));
  }
  const q = String(prompt || "").toLowerCase();
  const matched = DESIGN_AGENT_DEFS.filter((def) => def.keywords.some((k) => q.includes(k))).map((d) => d.id);

  // If user asks for a "full kit / package / all designs", wake all 4 in parallel.
  if (/\b(all|full kit|complete|pack|bundle|sab|charon|4 design|four design)\b/i.test(q) || q.includes("سب") || q.includes("چاروں")) {
    return DESIGN_AGENT_DEFS.map((d) => d.id);
  }
  if (matched.length > 0) return matched;
  // Default when a generic design prompt arrives: wake all 4 specialized design agents together as a team.
  return DESIGN_AGENT_DEFS.map((d) => d.id);
}

function extractThemeSnippet(prompt) {
  const clean = String(prompt || "Royal Golden Live Room").trim().replace(/\s+/g, " ");
  return clean.slice(0, 120);
}

function buildDesignSpecLocal(agentId, prompt) {
  const theme = extractThemeSnippet(prompt);
  const id = `des_${agentId.replace("_agent", "")}_${crypto.randomBytes(3).toString("hex")}`;

  switch (agentId) {
    case "gift_agent": {
      const spec = {
        id,
        category: "live_room_gift",
        name: `Gift: ${theme.slice(0, 48)}`,
        coinTier: 500,
        rarity: "Epic",
        durationMs: 2800,
        layers: ["3D glossy centerpiece", "radial golden sparkles", "heart/star confetti burst", "glowing shockwave ring"],
        colors: ["#FFD54F", "#FF6B6B", "#7C4DFF"],
        animationTimeline: [
          "0-400ms: Scale-in spring bounce from bottom mic tray to room center",
          "400-1800ms: Hover glow + rotating halo + floating coin sparkles",
          "1800-2800ms: Particle burst fade-out with shimmer trail toward recipient mic"
        ],
        soundCue: "bright_crystal_chime_with_soft_swoosh.ogg",
        assetPrompt: `Isometric 3D luxury mobile live-room virtual gift icon inspired by "${theme}", glossy enamel and gold metallic highlights, glowing cyan and violet rim light, transparent PNG style, centered, crisp silhouette, zero text`
      };
      return {
        id,
        agentId,
        agentName: "Gift Agent",
        urduLabel: "گفٹ ایجنٹ",
        category: "gift",
        title: spec.name,
        summary: `500 Coins • Epic • 2.8s burst animation • Crystal chime cue • 3 colors (${spec.colors.join(", ")})`,
        assetPrompt: spec.assetPrompt,
        specJson: JSON.stringify(spec, null, 2),
        copyText: `${spec.name}\nCategory: Live Room Gift (${spec.rarity}, ${spec.coinTier} coins)\nDuration: ${spec.durationMs}ms\nColors: ${spec.colors.join(", ")}\nAnimation:\n- ${spec.animationTimeline.join("\n- ")}\nSound Cue: ${spec.soundCue}\nImage Prompt: ${spec.assetPrompt}`,
        mode: "adk_blueprint"
      };
    }

    case "frame_agent": {
      const spec = {
        id,
        category: "profile_frame",
        name: `Frame: ${theme.slice(0, 48)}`,
        shape: "circular_avatar_ring",
        aspectRatio: "1:1",
        safeInnerCirclePct: 74,
        rarity: "VIP Royal",
        colors: ["#00E5FF", "#8B5CF6", "#FFD54F"],
        borderStyle: {
          outerStrokeDp: 5,
          innerGlowDp: 8,
          gradientAngleDeg: 135,
          ornamentPlacement: "Top crown crest + symmetrical side wings"
        },
        animationLoop: "Slow 4s rotating shimmer sweep along border arc (GPU lightweight, 60fps)",
        assetPrompt: `Luxury circular mobile profile avatar frame border inspired by "${theme}", hollow transparent center (74% clear area), metallic gold filigree blended with electric cyan and violet neon rim glow, symmetrical, crisp PNG overlay, zero text`
      };
      return {
        id,
        agentId,
        agentName: "Frame Agent",
        urduLabel: "فریم ایجنٹ",
        category: "frame",
        title: spec.name,
        summary: `1:1 circular ring • 74% clear center • VIP Royal • 4s shimmer loop (${spec.colors.join(", ")})`,
        assetPrompt: spec.assetPrompt,
        specJson: JSON.stringify(spec, null, 2),
        copyText: `${spec.name}\nCategory: Profile Avatar Frame (${spec.rarity})\nSafe Inner Center: ${spec.safeInnerCirclePct}%\nBorder: ${spec.borderStyle.outerStrokeDp}dp outer stroke, ${spec.borderStyle.innerGlowDp}dp glow\nColors: ${spec.colors.join(", ")}\nLoop: ${spec.animationLoop}\nImage Prompt: ${spec.assetPrompt}`,
        mode: "adk_blueprint"
      };
    }

    case "entry_agent": {
      const spec = {
        id,
        category: "room_entry_effect",
        name: `Entry: ${theme.slice(0, 48)}`,
        durationMs: 2600,
        position: "upper_third_ribbon_banner",
        colors: ["#141229", "#00E5FF", "#FFD54F"],
        timeline: [
          "0-350ms: Fast slide-in from right edge with comet trail particles",
          "350-2000ms: Spotlight sweep across user avatar + name + VIP badge + greeting text",
          "2000-2600ms: Smooth upward dissolve into golden sparkles"
        ],
        bannerTemplate: "Welcome {USER_NAME} (ID {USER_ID}) to the room!",
        soundCue: "subtle_vip_harp_whoosh_1s.ogg",
        performanceBudget: "Max 48 particles, Lottie/Compose Canvas under 120KB",
        assetPrompt: `Wide horizontal sleek glowing entrance ribbon banner background inspired by "${theme}", dark obsidian translucent base with gold and electric cyan speed lines, clean open center area for username text, game UI asset, zero text`
      };
      return {
        id,
        agentId,
        agentName: "Entry Agent",
        urduLabel: "انٹری ایجنٹ",
        category: "entry",
        title: spec.name,
        summary: `2.6s ribbon entrance • Comet trail + spotlight sweep • 48 particles max`,
        assetPrompt: spec.assetPrompt,
        specJson: JSON.stringify(spec, null, 2),
        copyText: `${spec.name}\nCategory: Room Entry Animation\nDuration: ${spec.durationMs}ms\nBanner Text: ${spec.bannerTemplate}\nColors: ${spec.colors.join(", ")}\nTimeline:\n- ${spec.timeline.join("\n- ")}\nSound Cue: ${spec.soundCue}\nImage Prompt: ${spec.assetPrompt}`,
        mode: "adk_blueprint"
      };
    }

    case "designer_agent":
    default: {
      const spec = {
        id,
        category: "visual_design",
        name: `Visual: ${theme.slice(0, 48)}`,
        aspectRatio: "16:9",
        palette: ["#0E0B22", "#00E5FF", "#9D4EDD", "#FFD54F"],
        composition: "Centered hero subject with generous dark negative space for live room seats and readable typography",
        exportTargets: ["1080x1920 Room Backdrop", "1280x720 Promo Banner", "512x512 Square Icon"],
        assetPrompt: `High-craft modern mobile app visual artwork inspired by "${theme}", deep midnight violet and obsidian atmosphere, luminous cyan and warm gold accents, ultra-clean composition, studio lighting, zero text or watermarks`
      };
      return {
        id,
        agentId: "designer_agent",
        agentName: "Designer Agent",
        urduLabel: "ڈیزائنر ایجنٹ",
        category: "visual",
        title: spec.name,
        summary: `16:9 + 9:16 + 1:1 visual kit • Palette ${spec.palette.join(", ")}`,
        assetPrompt: spec.assetPrompt,
        specJson: JSON.stringify(spec, null, 2),
        copyText: `${spec.name}\nCategory: General Visual Design\nPalette: ${spec.palette.join(", ")}\nComposition: ${spec.composition}\nExports: ${spec.exportTargets.join(", ")}\nImage Prompt: ${spec.assetPrompt}`,
        mode: "adk_blueprint"
      };
    }
  }
}

module.exports = {
  DESIGN_AGENT_DEFS,
  DESIGN_AGENT_MAP,
  detectRequestedDesignAgents,
  buildDesignSpecLocal
};
