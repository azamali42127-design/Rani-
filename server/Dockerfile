FROM node:22-alpine

WORKDIR /app
ENV NODE_ENV=production
ENV PORT=8080
ENV RANI_CORE_MODEL=models/gemini-3.5-flash-lite

COPY package.json package-lock.json* ./
RUN npm install --omit=dev --no-audit --no-fund --legacy-peer-deps

COPY server.js engineManager.js teamOrchestrator.js designAgents.js adkEngine.js langgraphEngine.js crewaiEngine.js frameworkRouter.js ./
COPY crewai_worker ./crewai_worker

RUN addgroup -S rani && adduser -S rani -G rani && chown -R rani:rani /app
USER rani

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=4s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/api/health || exit 1

CMD ["node", "server.js"]
