# Monivaiheinen rakennus (multi-stage build):
# 1) Go-kontissa käännetään staattinen binääri
# 2) ajokonttiin kopioidaan vain binääri (image on n. 20 Mt)
FROM docker.io/library/golang:1.27-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY . .
# CGO_ENABLED=0: puhdas Go-binääri. SQLite-ajuri (glebarez/sqlite ->
# modernc.org/sqlite) on kirjoitettu Go:lla, joten C-kääntäjää ei tarvita.
RUN CGO_ENABLED=0 go build -o /names-and-addresses .

FROM docker.io/library/alpine:3.22
WORKDIR /app
COPY --from=build /names-and-addresses /app/names-and-addresses
ENV DB_PATH=/app/data/names.db
RUN mkdir -p /app/data
EXPOSE 8082
CMD ["/app/names-and-addresses"]
