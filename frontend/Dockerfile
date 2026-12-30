FROM --platform=$BUILDPLATFORM node:22-alpine AS build

ARG APP_VERSION=unknown
ENV APP_VERSION=$APP_VERSION

WORKDIR /app

COPY package.json ./
COPY package-lock.json ./
RUN npm install
COPY . ./
RUN npm run build

FROM nginx:1.31-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --chmod=755 docker-entrypoint.sh /docker-entrypoint.d/50-public-urls.sh

COPY --from=build /app/build /usr/share/nginx/html
# The page as built, for docker-entrypoint.sh to start from.
RUN cp /usr/share/nginx/html/index.html /index.template.html
