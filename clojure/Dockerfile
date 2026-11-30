FROM docker.io/library/clojure:temurin-25-tools-deps-trixie-slim
WORKDIR /app
# Riippuvuudet ensin omaan kerrokseen (layer cache). -P = "prepare":
# lataa kirjastot ajamatta ohjelmaa.
COPY deps.edn .
RUN clojure -P
COPY src ./src
COPY resources ./resources
ENV DB_PATH=/app/data/names.db
RUN mkdir -p /app/data
EXPOSE 8085
# Lähdekoodi käännetään käynnistyksessä (muutama sekunti). Tuotannossa
# tehtäisiin valmiiksi käännetty uberjar (tools.build), kuten Springissä.
CMD ["clojure", "-J--enable-native-access=ALL-UNNAMED", "-M", "-m", "names-and-addresses.core"]
