import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/api": {
        target: process.env.TIFFIN_API_URL || "http://localhost:8080",
        // Keep the browser's Host so same-origin forms also work on alternate dev ports.
        changeOrigin: false,
      },
    },
  },
});
