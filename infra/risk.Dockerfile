FROM python:3.12.10-slim-bookworm
WORKDIR /app
COPY risk-service/requirements.lock ./
RUN pip install --no-cache-dir --require-hashes -r requirements.lock
COPY risk-service/app app/
USER 10001:10001
EXPOSE 8000
CMD ["python", "-m", "uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
