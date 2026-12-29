import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
const proxy = {
  "/api": {
    target: process.env.NEXUS_API_TARGET || "http://127.0.0.1:8080",
    changeOrigin: true,
  },
};
export default defineConfig({
  plugins: [react(), tailwindcss()],
  build: {
    rollupOptions: {
      output: {
        manualChunks: {
          material: ["@mui/material/Dialog", "@mui/material/styles"],
          forms: ["react-hook-form", "@hookform/resolvers/zod", "zod"],
        },
      },
    },
  },
  server: { proxy },
  preview: { proxy },
});
