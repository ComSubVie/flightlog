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

DOCKER ?= docker
BROWSER_CHECK_IMAGE := flightlog-browser-check
BROWSER_CHECK_NODE_MODULES_VOLUME := flightlog-browser-check-node-modules
BROWSER_CHECK_NPM_CACHE_VOLUME := flightlog-browser-check-npm-cache
BROWSER_CHECK_GRADLE_CACHE_VOLUME := flightlog-browser-check-gradle-cache
BROWSER_CHECK_BACKEND_GRADLE_LOCAL_VOLUME := flightlog-browser-check-backend-gradle-local

.PHONY: help env install format-markdown build build-backend build-frontend test test-backend test-frontend \
        check run run-dev run-backend run-frontend openapi user-guide clean \
        browser-check-image user-guide-container browser-check-container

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

# Dev-T24 revision 2 (human decision option (c)): the three targets below
# run guide generation and the browser check inside a disposable, Linux,
# English-locale-pinned container (frontend/Dockerfile.browser-check)
# instead of mutating the host OS locale. The container's own locale is
# fixed to en_US.UTF-8 no matter what LANG, LC_ALL, or LANGUAGE the
# invoking shell already has: none of the three is read while building the
# image, and none is forwarded with `docker run -e` below, so an inherited
# non-English value (for example `env LANG=de_AT.UTF-8 LC_ALL=de_AT.UTF-8
# LANGUAGE=de_AT make user-guide-container`) never reaches the container.
# The repository is bind-mounted read-write at /workspace so generated
# output (for example docs/user-guide) lands directly on the host; a
# separate named volume shadows only frontend/node_modules inside the
# container so its `npm ci` never overwrites the host's own, possibly
# non-Linux, node_modules; another shadows backend/.gradle (Gradle's
# project-local cache) so the container's root-owned writes there never
# land on the host's own copy of that directory. The container runs as
# root (the default Docker user), which is why the final `chown` restores
# the host user's ownership of the generated guide output and of the
# bind-mounted backend/build directory Gradle also writes into. The
# recipes below run `bash -c`, not `bash -lc`: a login shell sources
# /etc/profile, which on Debian unconditionally overwrites PATH and
# silently drops the JDK this image copies in (confirmed directly against
# this image), even though LANG, LC_ALL, and LANGUAGE are unaffected
# either way.
browser-check-image: ## Build the disposable English-locale (en_US.UTF-8) Linux container image for guide/browser-check runs
	$(DOCKER) build -f frontend/Dockerfile.browser-check -t $(BROWSER_CHECK_IMAGE) .

user-guide-container: browser-check-image ## Run `make user-guide` inside the disposable English-locale container
	$(DOCKER) run --rm --shm-size=1gb \
		-v "$(CURDIR):/workspace" \
		-v "$(BROWSER_CHECK_NODE_MODULES_VOLUME):/workspace/frontend/node_modules" \
		-v "$(BROWSER_CHECK_NPM_CACHE_VOLUME):/root/.npm" \
		-v "$(BROWSER_CHECK_GRADLE_CACHE_VOLUME):/root/.gradle" \
		-v "$(BROWSER_CHECK_BACKEND_GRADLE_LOCAL_VOLUME):/workspace/backend/.gradle" \
		-w /workspace \
		$(BROWSER_CHECK_IMAGE) \
		bash -c 'cd frontend && npm ci && cd .. && make user-guide && chown -R $(shell id -u):$(shell id -g) docs/user-guide && (chown -R $(shell id -u):$(shell id -g) backend/build 2>/dev/null || true)'

browser-check-container: browser-check-image ## Run `npm run browser-check` inside the disposable English-locale container
	$(DOCKER) run --rm --shm-size=1gb \
		-v "$(CURDIR):/workspace" \
		-v "$(BROWSER_CHECK_NODE_MODULES_VOLUME):/workspace/frontend/node_modules" \
		-v "$(BROWSER_CHECK_NPM_CACHE_VOLUME):/root/.npm" \
		-v "$(BROWSER_CHECK_GRADLE_CACHE_VOLUME):/root/.gradle" \
		-v "$(BROWSER_CHECK_BACKEND_GRADLE_LOCAL_VOLUME):/workspace/backend/.gradle" \
		-w /workspace/frontend \
		$(BROWSER_CHECK_IMAGE) \
		bash -c 'npm ci && npm run browser-check && (chown -R $(shell id -u):$(shell id -g) ../backend/build 2>/dev/null || true)'

clean: ## Remove build outputs
	cd $(BACKEND) && ./gradlew clean
	rm -rf $(FRONTEND)/dist
