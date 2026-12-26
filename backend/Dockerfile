FROM node:20-alpine
ENV NODE_ENV=production
WORKDIR /srv/keeyx
COPY package*.json ./
RUN npm install --omit=dev && npm cache clean --force
COPY src ./src
COPY migrations ./migrations
USER node
EXPOSE 8080
CMD ["node", "src/server.js"]
