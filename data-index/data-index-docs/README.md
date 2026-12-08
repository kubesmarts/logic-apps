# Data Index Documentation

This module contains the Data Index documentation built with Antora.

## Building the Documentation

The documentation is automatically built when you build the parent project:

```bash
cd data-index
mvn clean package
```

Or build just the docs:

```bash
cd data-index-docs
mvn clean package
```

You can also build directly with npm:

```bash
cd data-index/data-index-docs
npm run build
```

## Output

**Generated HTML:** `target/generated-docs/`

**Packaged JAR:** `target/data-index-docs-2.0.0-SNAPSHOT.jar`
- Resources location: `META-INF/resources/docs/`

## Viewing the Documentation

### Option 1: Included in Data Index Service (Default)

The documentation is automatically included in the `data-index-service` application and served at:

**URL:** `http://localhost:8080/docs`

When you run the data-index-service:
```bash
cd ../data-index-service
mvn quarkus:dev
```

Then open: http://localhost:8080/docs

### Option 2: Standalone

Open the generated HTML directly:

```bash
open target/generated-docs/index.html
```

Or build and serve with a local web server:

```bash
cd data-index
make docs-serve             # http://localhost:8081
make docs-serve PORT=9000   # another port
```

Also `make docs-build`, `make docs-open` and `make docs-clean`.

## Documentation Structure

Pages follow [Diátaxis](https://diataxis.fr):

```
modules/ROOT/
├── nav.adoc
└── pages/
    ├── index.adoc
    ├── tutorials/     # Learn by doing: run the image locally
    ├── how-to/        # Tasks: connect a backend, run migrations, troubleshoot
    ├── reference/     # Facts: images, configuration, endpoints, GraphQL, schema
    └── explanation/   # Concepts: architecture, ingestion modes, idempotency
```

Kubernetes, Helm and collector deployment belong to the [logic-operator docs](https://kubesmarts.org/logic-operator), not here.

## Editing Documentation

1. Edit AsciiDoc files in `modules/ROOT/pages/`
2. Update navigation in `modules/ROOT/nav.adoc`
3. Rebuild with `make docs-build` (keep `make docs-serve` running in another terminal and refresh)
4. View changes at `http://localhost:8081` or `target/generated-docs/index.html`

## Diagrams

Diagrams in `modules/ROOT/images/diagrams/` come from the [Logic Apps — Diagrams](https://www.figma.com/design/vt7z2V0FLqxVCvsN6inYVM) Figma file, which also holds the component library (colours, text styles, nodes).
Edit them in Figma, not in the SVG.

Each frame is 886 px wide, so it shows at about 1:1 in the page.
Export the frame as SVG with text kept as text, then embed a subset of Inter so the file renders the same everywhere (about 20–50 KB per diagram).

## Antora Configuration

- **Playbook:** `antora-playbook.yaml` - Site configuration
- **Component:** `antora.yml` - Component metadata
- **UI Bundle:** Default Antora UI (GitLab)

## Dependencies

- Node.js (installed via frontend-maven-plugin)
- NPM packages:
  - `@antora/cli` - Antora command-line interface
  - `@antora/site-generator` - Site generator
  - `nodemon` - Auto rebuild/restart during docs development

These are automatically installed during the build.

## Production

The documentation is packaged into the `data-index-service` container image and accessible at `/docs` when the service is running.

This allows operations teams to quickly access the manual without leaving the application.
