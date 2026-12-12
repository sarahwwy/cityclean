FROM node:22-alpine AS builder
WORKDIR /build
RUN corepack enable
COPY . .
RUN pnpm install && pnpm build

FROM nginx:1.27-alpine
COPY --from=builder /build/dist /usr/share/nginx/html
EXPOSE 80
