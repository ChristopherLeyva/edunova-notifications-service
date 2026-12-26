# Stage 1: build the application. Keep dependency resolution in its own
# layer so source-only changes do not redownload Maven dependencies.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml .
RUN mvn -q -B dependency:go-offline --no-transfer-progress

COPY src ./src
RUN mvn -q -B package -Dmaven.test.skip=true --no-transfer-progress

# Stage 2: link only the Java modules required by Notifications.
FROM eclipse-temurin:21-jdk-alpine AS jre-build
RUN jlink \
    --add-modules java.base,java.desktop,java.logging,java.management,java.naming,java.net.http,java.security.jgss,java.security.sasl,java.sql,java.xml,jdk.crypto.ec,jdk.management,jdk.naming.dns,jdk.net,jdk.unsupported,jdk.zipfs \
    --strip-debug \
    --no-man-pages \
    --no-header-files \
    --compress=2 \
    --output /jre

# Stage 3: production image. Maven and the full JDK are not copied here.
FROM alpine:3.23
RUN apk add --no-cache libstdc++ \
    && addgroup -S app \
    && adduser -S -G app app

ARG VCS_REF=unknown
LABEL org.opencontainers.image.revision="${VCS_REF}"

WORKDIR /app
COPY --from=jre-build /jre /jre
COPY --from=build --chown=app:app /build/target/*.jar app.jar

USER app:app
ENV PATH="/jre/bin:${PATH}" \
    JAVA_TOOL_OPTIONS="-Xms24m -Xmx64m -Xss512k -XX:MaxMetaspaceSize=80m -XX:MaxDirectMemorySize=12m -XX:ReservedCodeCacheSize=16m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Dreactor.netty.ioWorkerCount=2" \
    SPRING_SQL_INIT_SEPARATOR="^^^ END OF SCRIPT ^^^"

# Enforce a strict <250 MB (decimal) uncompressed root-filesystem budget.
# Docker image sizes include layer metadata too, so this guard intentionally
# leaves a small margin below the deployment limit.
RUN rootfs_kb="$(du -sk /bin /etc /home /lib /media /mnt /opt /root /run /sbin /srv /tmp /usr /var /app /jre 2>/dev/null \
      | awk '{total += $1} END {print total}')" \
    && max_rootfs_kb=240000 \
    && if [ "$rootfs_kb" -ge "$max_rootfs_kb" ]; then \
         echo "Notifications root filesystem is ${rootfs_kb} KiB; maximum is below ${max_rootfs_kb} KiB" >&2; \
         exit 1; \
       fi

EXPOSE 5088
ENTRYPOINT ["java", "-jar", "app.jar"]
