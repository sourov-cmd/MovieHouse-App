# The whole box. No dependencies on purpose: node:22-alpine plus one file.
FROM node:22-alpine
WORKDIR /app
COPY server.mjs ./
ENV PORT=8080
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s CMD wget -qO- http://127.0.0.1:8080/health || exit 1
CMD ["node", "server.mjs"]
