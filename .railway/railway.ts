import { defineRailway, github, preserve, project, service, volume } from "railway/iac";

// Railway does not read this file when it deploys. See "Railway" in the README.
export default defineRailway(() => {
  // The database is here. With another name the plan replaces the volume and the data is lost.
  const data = volume("familysearch-mcp-data", { region: "europe-west4-drams3a", sizeMB: 500 });

  const server = service("familysearch-mcp", {
    // Every push to main is deployed once its checks pass
    source: github("nixel2007/familysearch-mcp", { branch: "main", checkSuites: true }),
    build: { builder: "DOCKERFILE", dockerfilePath: "Dockerfile" },
    healthcheck: "/actuator/health",
    healthcheckTimeout: 120,
    // Only one: the database is a file that a second copy cannot open
    replicas: { "europe-west4-drams3a": 1 },
    volumeMounts: { "/data": data },
    env: {
      APP_PUBLIC_URL: "https://${{RAILWAY_PUBLIC_DOMAIN}}",
      APP_DATA_DIR: "/data",
      // Lets requests to FamilySearch finish before the old version stops
      RAILWAY_DEPLOYMENT_DRAINING_SECONDS: "35",
      // Railway mounts volumes for root
      RAILWAY_RUN_UID: "0",
      // Set in Railway and never written here
      APP_ALLOWED_EMAILS: preserve(),
      APP_CLIENT_SECRET: preserve(),
      GOOGLE_CLIENT_ID: preserve(),
      GOOGLE_CLIENT_SECRET: preserve(),
    },
  });

  return project("familysearch-mcp", { resources: [data, server] });
});
