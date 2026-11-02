FROM postgres:18-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends python3 python3-boto3 ca-certificates curl \
    && rm -rf /var/lib/apt/lists/*
# Railway runs amd64 here. Verify the official age 1.3.2 artifact before using it.
RUN curl -fsSL https://github.com/FiloSottile/age/releases/download/v1.3.2/age-v1.3.2-linux-amd64.tar.gz -o /tmp/age.tar.gz \
    && echo 'cbe24006683f8eb669266162894b9a522a1af52f2665fbc63a4bb032ed26ac10  /tmp/age.tar.gz' | sha256sum -c - \
    && tar -xzf /tmp/age.tar.gz -C /tmp \
    && install -m 0755 /tmp/age/age /usr/local/bin/age \
    && rm -rf /tmp/age /tmp/age.tar.gz
WORKDIR /opt/oripa-backup
COPY --chown=postgres:postgres ops/backup/worker.py ./worker.py
USER postgres
ENTRYPOINT ["python3", "-B", "worker.py"]
