# Frontend image: the React app is built with Vite and served by Caddy (deploy/Caddyfile, mounted at run time).
# Build: docker build --build-arg VITE_BACKEND_URL=https://<domain> -t unidocs-web frontend

# ---- build ----
FROM node:22-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
# Public origin of the site. The API is called through /api on the same origin either way; Google sign-in is a page
# navigation to <origin>/oauth2/authorization/google, which needs the absolute address (src/api/axios.js).
ARG VITE_BACKEND_URL=""
ARG VITE_APP_TIME_ZONE=""
ENV VITE_BACKEND_URL=$VITE_BACKEND_URL \
    VITE_APP_TIME_ZONE=$VITE_APP_TIME_ZONE
RUN npm run build

# ---- serve ----
FROM caddy:2-alpine
COPY --from=build /build/dist /srv
