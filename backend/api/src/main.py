from fastapi import FastAPI
from endpoints.health import router as health_router

app = FastAPI(title="LaserPurrrsue Backend")

app.include_router(health_router)

@app.get("/")
def root():
    return {"message": "LaserPurrrsue backend running"}
