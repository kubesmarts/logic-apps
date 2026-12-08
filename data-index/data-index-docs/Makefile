# Build and serve the Data Index documentation (Antora) locally.
#
#   make serve            build, then serve on http://localhost:8081
#   make serve PORT=9000  use another port

.PHONY: help build serve open clean

PORT ?= 8081
SITE := target/generated-docs

help: ## Show targets
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-8s %s\n", $$1, $$2}'

node_modules/.package-lock.json: package.json package-lock.json
	npm ci --no-audit --no-fund

build: node_modules/.package-lock.json ## Generate the site into target/generated-docs
	npm run build

serve: build ## Build, then serve the site on http://localhost:$(PORT)
	@echo "Serving http://localhost:$(PORT) (Ctrl+C to stop)"
	python3 -m http.server $(PORT) --bind 127.0.0.1 --directory $(SITE)

open: ## Open the generated site without a server
	open $(SITE)/index.html 2>/dev/null || xdg-open $(SITE)/index.html

clean: ## Delete the generated site
	rm -rf $(SITE)
