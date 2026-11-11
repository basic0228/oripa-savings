FROM node:22-bookworm-slim AS ui
WORKDIR /build
COPY package.json package-lock.json tsconfig.json tsconfig.test.json ./
RUN npm ci --ignore-scripts
COPY apps/mobile ./apps/mobile
COPY packages/contracts ./packages/contracts
COPY tests ./tests
COPY backend/src/main/resources/rarity/pack-rarity-v1.json ./backend/src/main/resources/rarity/pack-rarity-v1.json
COPY backend/src/test/resources/rarity/primary58-candidate-counts.jsonl ./backend/src/test/resources/rarity/primary58-candidate-counts.jsonl
COPY scripts/build-server-ui.mjs ./scripts/build-server-ui.mjs
RUN npm test && VITE_CATALOG_PUBLISHED=true npm run build:server

FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /build
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src
COPY --from=ui /build/dist-server ./dist-server
RUN mvn -B -f backend/pom.xml -Ppublic-web -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=backend /build/backend/target/oripa-mock-backend-0.2.0.jar /app/app.jar
ENV SPRING_PROFILES_ACTIVE=railway FINANCE_PROVIDER=MOCK ALLOW_LIVE_TRANSFERS=false
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
