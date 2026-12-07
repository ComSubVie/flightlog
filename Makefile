# FlightLog - build, test and run the complete application.
# Run `make help` for available targets.

SHELL := /bin/bash
.DEFAULT_GOAL := help

ifneq (,$(wildcard .env))
include .env
export
endif

BACKEND  := backend
FRONTEND := frontend

.PHONY: help env install format-markdown build build-backend build-frontend test test-backend test-frontend \
        check run run-dev run-backend run-frontend openapi user-guide clean

help: ## Show this help
	@awk 'BEGIN {FS = ":.*##"} /^[a-zA-Z_-]+:.*##/ {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}' $(MAKEFILE_LIST)

env: ## Create .env from .env.example if missing
	@test -f .env || { cp .env.example .env && echo "Created .env - review the values."; }

install: ## Install frontend dependencies
	cd $(FRONTEND) && npm ci || (cd $(FRONTEND) && npm install)

format-markdown: install ## Format Markdown files: make format-markdown FILES="path/to/file.md ..."
	@test -n "$(strip $(FILES))" || { echo 'Usage: make format-markdown FILES="path/to/file.md ..."' >&2; exit 2; }
	cd $(FRONTEND) && npx prettier --write $(addprefix ../,$(FILES))

build: build-backend build-frontend ## Build backend and frontend

build-backend: ## Assemble the backend (no tests)
	cd $(BACKEND) && ./gradlew assemble

build-frontend: install ## Typecheck and build the frontend
	cd $(FRONTEND) && npm run build

test: test-backend test-frontend ## Run all tests

test-backend: ## Run backend tests
	cd $(BACKEND) && ./gradlew test

test-frontend: install ## Typecheck and run frontend tests
	cd $(FRONTEND) && npm run typecheck && npm test

check: ## Full verification: backend checkstyle, build, tests
	cd $(BACKEND) && ./gradlew checkstyleMain
	$(MAKE) build test

run: env ## Start backend and frontend dev server (Ctrl+C stops both)
	@trap 'kill 0' INT TERM EXIT; \
	$(MAKE) --no-print-directory run-backend & \
	$(MAKE) --no-print-directory run-frontend & \
	wait

DEV_GRADLE ?= ./gradlew
DEV_NPM ?= npm

run-dev: ## Start a fresh seeded dev backend and the Vite frontend (Ctrl+C stops both)
	@set -u; set -m; \
	backend_pid=; frontend_pid=; \
	cleanup() { \
		for pid in "$$backend_pid" "$$frontend_pid"; do \
			if [ -n "$$pid" ] && kill -0 -- "-$$pid" 2>/dev/null; then kill -TERM -- "-$$pid" 2>/dev/null || true; fi; \
		done; \
		sleep 1; \
		for pid in "$$backend_pid" "$$frontend_pid"; do \
			if [ -n "$$pid" ] && kill -0 -- "-$$pid" 2>/dev/null; then kill -KILL -- "-$$pid" 2>/dev/null || true; fi; \
		done; \
		for pid in "$$backend_pid" "$$frontend_pid"; do \
			if [ -n "$$pid" ]; then wait "$$pid" 2>/dev/null || true; fi; \
		done; \
	}; \
	trap cleanup EXIT; \
	trap 'exit 130' INT; \
	trap 'exit 143' TERM; \
	( cd $(BACKEND) && export SPRING_PROFILES_ACTIVE=dev; \
	  if [ -n "$(DEV_DATA_FILE)" ]; then export FLIGHTLOG_DEV_DATA_FILE="$(DEV_DATA_FILE)"; \
	  else unset FLIGHTLOG_DEV_DATA_FILE; fi; \
	  "$(DEV_GRADLE)" bootRun ) & backend_pid=$$!; \
	( cd $(FRONTEND) && "$(DEV_NPM)" run dev ) & frontend_pid=$$!; \
	while :; do \
		if ! kill -0 "$$backend_pid" 2>/dev/null; then \
			status=0; wait "$$backend_pid" || status=$$?; \
			if [ "$$status" -ne 0 ]; then echo "Dev backend exited with status $$status." >&2; exit "$$status"; fi; \
			echo "Dev backend stopped."; exit 0; \
		fi; \
		if ! kill -0 "$$frontend_pid" 2>/dev/null; then \
			status=0; wait "$$frontend_pid" || status=$$?; \
			if [ "$$status" -ne 0 ]; then echo "Dev frontend exited with status $$status." >&2; exit "$$status"; fi; \
			echo "Dev frontend stopped."; exit 0; \
		fi; \
		sleep 1 & wait $$!; \
	done

run-backend: ## Start the backend on :8080
	@test -n "$(FLIGHTLOG_ADMIN_USERNAME)" || echo "Note: no initial admin configured (see .env.example)"
	cd $(BACKEND) && ./gradlew bootRun

run-frontend: install ## Start the Vite dev server
	cd $(FRONTEND) && npm run dev

openapi: ## Regenerate contracts/openapi.yaml
	cd $(BACKEND) && ./gradlew generateOpenApi

user-guide: ## Generate local role-specific guides from real browser journeys
	cd $(FRONTEND) && node tools/user-guide.mjs

clean: ## Remove build outputs
	cd $(BACKEND) && ./gradlew clean
	rm -rf $(FRONTEND)/dist
