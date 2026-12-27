FROM node:26-slim AS app
WORKDIR /src/web
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-fund --no-audit
COPY web ./
COPY eval_manifest.json /src/
RUN npm run build

FROM python:3.14-slim
WORKDIR /app
COPY server/requirements.txt server/requirements.txt
RUN pip install --no-cache-dir -r server/requirements.txt && pip uninstall -y --quiet setuptools pip && rm -rf /usr/local/lib/python3.14/ensurepip && useradd --no-create-home --uid 10001 app
COPY server server
COPY web/src/core/key.ts web/src/core/key.ts
COPY web/public/ledger web/public/ledger
COPY --from=app /src/web/dist web/dist
USER app
ENV DS_HOST=0.0.0.0 PYTHONUNBUFFERED=1
EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s CMD ["python", "-c", "import urllib.request as u; u.urlopen('http://127.0.0.1:8000/api/health', timeout=4)"]
CMD ["python", "-m", "server"]
