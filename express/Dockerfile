FROM docker.io/library/node:24-trixie-slim
WORKDIR /app
# Riippuvuudet ensin omaan kerrokseen (layer cache).
# npm ci asentaa täsmälleen package-lock.jsonin mukaiset versiot.
# sqlite3 on natiivimoduuli; sen asennusskripti lataa valmiin binäärin, joka
# vaatii uuden glibc:n (siksi trixie-pohjainen image).
# Skriptin ajo on sallittu package.jsonin allowScripts-kentässä.
COPY package.json package-lock.json ./
RUN npm ci --omit=dev
COPY src ./src
COPY views ./views
COPY public ./public
COPY db ./db
ENV DB_PATH=/app/data/names.db NODE_ENV=production
RUN mkdir -p /app/data
EXPOSE 8084
CMD ["node", "src/app.js"]
