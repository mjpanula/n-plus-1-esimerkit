FROM docker.io/library/python:3.14-slim
WORKDIR /app
# Riippuvuudet ensin omaan kerrokseen (layer cache)
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY app ./app
COPY db ./db
ENV DB_PATH=/app/data/names.db
RUN mkdir -p /app/data
EXPOSE 8083
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8083"]
