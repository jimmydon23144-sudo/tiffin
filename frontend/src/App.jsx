import React from "react";
import { Routes, Route } from "react-router-dom";
import LandingPage from "./pages/LandingPage.jsx";
import SuperAdminPage from "./pages/SuperAdminPage.jsx";
import StorefrontPage from "./pages/StorefrontPage.jsx";
import AdminPage from "./pages/AdminPage.jsx";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/admin" element={<SuperAdminPage />} />
      <Route path="/:slug" element={<StorefrontPage />} />
      <Route path="/:slug/admin" element={<AdminPage />} />
    </Routes>
  );
}
