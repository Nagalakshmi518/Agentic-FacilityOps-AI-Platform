FROM python:3.11-slim

WORKDIR /app

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    ML_SERVICE_HOST=0.0.0.0 \
    ML_SERVICE_PORT=8000 \
    ML_MODEL_DIR=/app/models \
    ML_DATA_DIR=/app/data

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app ./app
COPY tests ./tests
COPY models ./models
COPY data/data_quality_report.json ./data/data_quality_report.json
COPY data/DATA_QUALITY_REPORT.md ./data/DATA_QUALITY_REPORT.md

# Ensure legacy inference_service baseline artifacts exist if models dir was empty
RUN if [ ! -f /app/models/energy_model.joblib ]; then python -m app.training.evaluate_models; fi

EXPOSE 8000

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
