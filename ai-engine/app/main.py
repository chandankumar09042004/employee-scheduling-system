from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.schemas import (
    ScheduleGenerationRequest,
    ScheduleGenerationResponse,
    ScheduleValidationRequest,
    ScheduleValidationResponse,
)
from app.solver import generate_optimized_schedule, validate_proposed_schedule

app = FastAPI(
    title="ShiftFlow AI Scheduling Engine",
    description="Constraint-optimization roster solver powered by Google OR-Tools CP-SAT",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health")
def health_check():
    return {
        "status": "UP",
        "service": "shiftflow-ai-engine",
        "solver": "OR-Tools CP-SAT",
    }


@app.post("/api/v1/schedule/generate", response_model=ScheduleGenerationResponse)
def generate_schedule(request: ScheduleGenerationRequest):
    return generate_optimized_schedule(request)


@app.post("/api/v1/schedule/validate", response_model=ScheduleValidationResponse)
def validate_schedule(request: ScheduleValidationRequest):
    return validate_proposed_schedule(request)
