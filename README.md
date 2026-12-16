# ForgeAI Studio — AI SaaS App Builder & Deployment Platform

> **Holistic README & Architecture Reference** for a **Spring Boot / Spring AI** monolith implementing an end-to-end AI application builder (Lovable-style): conversational code generation, live file tree & Sandpack preview, MinIO object storage, PostgreSQL metadata, JWT authentication/authorization, Stripe subscriptions/billing, and automated Kubernetes (`KinD`) deployments routed dynamically via a Redis-backed reverse proxy.

---

## Table of Contents

1. [Overview & Core Capabilities](#overview--core-capabilities)
2. [System Architecture](#system-architecture)
3. [End-to-End Workflows](#end-to-end-workflows)
4. [Database Schema (PostgreSQL)](#database-schema-postgresql)
5. [Project Structure](#project-structure)
6. [Configuration & Environment Variables](#configuration--environment-variables)
7. [Local Development Setup (KinD + Dependencies)](#local-development-setup-kind--dependencies)
8. [API Surface Overview](#api-surface-overview)
9. [Security, Sandboxing & Operational Notes](#security-sandboxing--operational-notes)
10. [Optional Files You Can Share for Tighter Alignment](#optional-files-you-can-share-for-tighter-alignment)

---

## Overview & Core Capabilities

**ForgeAI Studio** is a modular monolith built on **Spring Boot** and **Spring AI** that lets users prompt an LLM to scaffold, iterate on, preview, and deploy full-stack or frontend web applications.

* **AI SaaS Code Generation:** Multi-turn prompt-to-code generation using Spring AI (`ChatClient`, structured outputs/tool calling, and streaming responses) to create and patch project files cleanly.
* **Interactive Code Tree & Sandpack Preview:** Browse generated files in a hierarchical project tree, inspect/edit code, and render a live in-browser preview powered by **Sandpack** without waiting for a full container build on every edit.
* **Object Storage via MinIO:** Stores generated source snapshots, build artifacts, static bundles, and user/project assets in versioned/structured MinIO buckets.
* **Relational Metadata in PostgreSQL:** Persists users, workspaces, projects, generation turns/messages, file manifests, subscription tiers, usage quotas, and deployment records.
* **JWT Authentication & Authorization:** Stateless access/refresh token flows with role-based and workspace-scoped authorization (`OWNER`, `EDITOR`, `VIEWER`, `ADMIN`).
* **Stripe Payments & Subscriptions:** Manages SaaS plans, credit/generation quotas, checkout sessions, customer portal links, and webhook-driven entitlement updates.
* **KinD Kubernetes Deployments + Redis Reverse Proxy:** Packages and deploys user apps into a local **KinD** (`Kubernetes in Docker`) cluster as isolated Pods/Services/Ingresses, while **Redis** stores dynamic routing mappings (`subdomain`/`path` -> upstream target) consumed by the reverse proxy.

---

## System Architecture

```text
+-----------------------------------------------------------------------------------+
|                                   Browser Client                                  |
|  [Prompt & Chat UI]  [File Tree & Code Editor]  [Sandpack Live Preview]  [Billing] |
+------------------------------------+----------------------------------------------+
                                     | HTTPS / WebSocket / SSE (JWT)
                                     v
+-----------------------------------------------------------------------------------+
|                     Spring Boot Monolith (Spring AI + Security)                   |
|                                                                                   |
|  +--------------------+  +--------------------+  +-----------------------------+  |
|  | Auth & RBAC Module |  | Billing Module     |  | AI Codegen & Project Module |  |
|  | (JWT + Spring Sec) |  | (Stripe SDK/Hooks) |  | (Spring AI + File Manifest) |  |
|  +---------+----------+  +---------+----------+  +--------------+--------------+  |
|            |                       |                            |                 |
|            +-----------+-----------+----------------------------+                 |
|                        |                                                          |
|          +-------------+-------------+             +--------------+--------------+  |
|          |                           |             | Deployment Orchestrator     |  |
|          v                           v             | (Fabric8 / kubectl / KinD)  |  |
|  +---------------+           +---------------+   +--------------+--------------+  |
|  |  PostgreSQL   |           |     MinIO     |                  |                 |
|  | (Metadata &   |           | (Source &     |                  | (1) Apply K8s  |
|  |  Billing)     |           |  Artifacts)   |                  |     Manifests   |
|  +---------------+           +---------------+                  | (2) Write Route |
|                                                                 v                 |
|                                                         +---------------+         |
|                                                         |     Redis     |         |
|                                                         | (Route Table) |         |
|                                                         +-------+-------+         |
+-----------------------------------------------------------------|-----------------+
                                                                  | Reads dynamic
                                                                  v routes
+-----------------------------------------------------------------------------------+
|                   Reverse Proxy  --->  KinD Kubernetes Cluster                    |
|  *.apps.local / /p/{slug}              Namespace: forge-apps                     |
|                                        [App Pod A]  [App Pod B]  [App Pod C]    |
+-----------------------------------------------------------------------------------+
