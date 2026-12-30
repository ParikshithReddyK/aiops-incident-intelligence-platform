# Match the Python minor version used to train the local model.
FROM python:3.14-slim AS build
ENV PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PIP_NO_CACHE_DIR=1
WORKDIR /build
COPY requirements.txt requirements-ml.txt model-runtime-constraints.txt ./
RUN python -m venv /opt/venv \
    && /opt/venv/bin/python -m pip install \
        --only-binary=:all: \
        --requirement requirements-ml.txt \
        --constraint model-runtime-constraints.txt \
    && /opt/venv/bin/python -m pip check

FROM python:3.14-slim
ENV PATH="/opt/venv/bin:$PATH" \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    AIOPS_MODEL_DIR=/models/isolation_forest
RUN groupadd --gid 10001 aiops \
    && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin aiops \
    && mkdir -p /models/isolation_forest /app
WORKDIR /app
COPY --from=build /opt/venv /opt/venv
COPY app ./app
USER 10001:10001
EXPOSE 8000
# Liveness is independent of whether a model has been provisioned.
HEALTHCHECK --interval=15s --timeout=5s --start-period=20s --retries=5 \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=4).close()"
CMD ["python", "-m", "uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
