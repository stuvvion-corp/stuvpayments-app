# La app web. Antes: ./gradlew :webApp:wasmJsBrowserDistribution (ops/release.sh de stuvvion-infra hace los dos pasos).
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/nginx.conf
COPY webApp/build/dist/wasmJs/productionExecutable/ /usr/share/nginx/html/
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=3 CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1
