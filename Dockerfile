FROM ubuntu:24.04 AS flutter
ENV PATH="/opt/flutter/bin:${PATH}" FLUTTER_SUPPRESS_ANALYTICS=true
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl git unzip xz-utils \
    && rm -rf /var/lib/apt/lists/* \
    && git clone --branch 3.50.1 --depth 1 https://github.com/flutter/flutter.git /opt/flutter
RUN flutter precache --web
RUN curl -fsSL --retry 3 \
        https://chrome-infra-packages.appspot.com/dl/flutter/flutter_font_fallbacks/+/eafae0f49fbf9af7858049ad666b7223bdd7588162d8a687ec7870eb5952055d \
        -o /tmp/flutter-font-fallbacks.zip \
    && unzip -q /tmp/flutter-font-fallbacks.zip '*.woff2' LICENSE.txt -d /opt/flutter-font-fallbacks \
    && rm /tmp/flutter-font-fallbacks.zip
WORKDIR /frontend
COPY frontend/pubspec.yaml ./
RUN flutter pub get
COPY frontend/ ./
RUN flutter build web --release --no-web-resources-cdn \
    && cp -R /opt/flutter-font-fallbacks build/web/fontes-fallback

FROM maven:3.9-eclipse-temurin-25 AS backend
WORKDIR /backend
COPY backend/pom.xml ./
COPY backend/src/ src/
COPY --from=flutter /frontend/build/web/ src/main/resources/static/
RUN mvn -B package

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=backend /backend/target/controle-financeiro-0.1.0-SNAPSHOT.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
