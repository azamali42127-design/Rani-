"""Official Python CrewAI sidecar worker for Rani AI (optional Railway/Docker service)."""

import os
from typing import List, Optional
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel

app = FastAPI(title="Rani AI CrewAI Worker", version="1.0.0")

ROLE_SPECS = {
    "designer_agent": (
        "Lead Visual & Asset Designer",
        "Create crisp images, posters, banners, and room visual concepts.",
        "Senior mobile visual designer focused on high-contrast dark live-room graphics.",
    ),
    "gift_agent": (
        "Live Room Virtual Gift & VFX Architect",
        "Design interactive room gifts with coin tiers, particle bursts, and sound cues.",
        "Specialist in animated virtual gift economies for 50-user voice/video rooms.",
    ),
    "frame_agent": (
        "Profile Frame & Avatar Border Artist",
        "Craft circular avatar frames, glowing borders, and rarity specs.",
        "Artist focused on VIP metallic rings and lightweight 60fps shimmering borders.",
    ),
    "entry_agent": (
        "Room Entrance Effect Choreographer",
        "Design entrance banners, slide-in particle timelines, and welcome sound cues.",
        "Motion director creating 2-3s Android-friendly entrance animations.",
    ),
}


class CrewRunRequest(BaseModel):
    prompt: str
    agentIds: Optional[List[str]] = None
    processMode: str = "parallel"
    model: str = "models/gemini-3.5-flash-lite"


@app.get("/health")
def health():
    return {"ok": True, "service": "rani-crewai-worker", "model": os.getenv("RANI_CORE_MODEL", "models/gemini-3.5-flash-lite")}


@app.post("/run")
def run_crew(req: CrewRunRequest, authorization: Optional[str] = Header(default=None)):
    expected = os.getenv("CREWAI_WORKER_TOKEN", "").strip()
    if expected and authorization != f"Bearer {expected}":
        raise HTTPException(status_code=401, detail="Unauthorized")

    from crewai import Agent, Crew, Process, Task

    target_ids = req.agentIds or list(ROLE_SPECS.keys())
    model_name = f"gemini/{req.model}"
    agents = []
    tasks = []

    for aid in target_ids:
        role, goal, backstory = ROLE_SPECS.get(
            aid, ("Specialist Agent", "Complete delegated task cleanly.", "Rani AI Crew member.")
        )
        ag = Agent(role=role, goal=goal, backstory=backstory, llm=model_name, verbose=False)
        tk = Task(
            description=f"Create a concise copy-ready design spec for: {req.prompt}",
            expected_output="Plain structured design summary with colors, timeline, and asset prompt.",
            agent=ag,
        )
        agents.append(ag)
        tasks.append(tk)

    crew = Crew(agents=agents, tasks=tasks, process=Process.sequential, verbose=False)
    output = str(crew.kickoff())
    return {
        "ok": True,
        "framework": "crewai",
        "coreModel": req.model,
        "agentsWoken": target_ids,
        "agentsSleepingAfter": True,
        "designs": [
            {
                "id": f"crew_{aid}",
                "agentId": aid,
                "agentName": aid.replace("_", " ").title(),
                "category": aid.replace("_agent", ""),
                "title": f"{aid}: {req.prompt[:42]}",
                "summary": output[:220],
                "copyText": output,
                "mode": "python_crewai",
            }
            for aid in target_ids
        ],
        "combinedText": output,
    }
