FROM python:3.11-slim
WORKDIR /srv/carpal
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && useradd --system --uid 10001 --create-home carpal && mkdir -p /data && chown carpal /data
COPY app.py .
COPY templates templates
COPY static static
USER carpal
ENV CARPAL_DB=/data/carpal.sqlite3 HTTPS=1
EXPOSE 8000
CMD ["gunicorn","--workers","1","--threads","4","--bind","0.0.0.0:8000","app:app"]
