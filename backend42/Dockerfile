FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202
WORKDIR /service
ENV NODE_ENV=production
COPY package.json package-lock.json ./
RUN npm ci --omit=dev --ignore-scripts --no-audit --no-fund
COPY agenda101.mjs openai101.mjs budget101.mjs memory81.mjs orchestration71.mjs adapter70.mjs registry70.mjs runtime70.mjs providers.mjs capabilities.mjs asr.mjs compute.mjs ledger.mjs server.mjs qwen.mjs plan.mjs eleven.mjs ./
USER node
CMD ["node", "server.mjs"]
