# aquila-page

`aquila-page` is the pages module of Aquila CMS, a headless content management system for Java websites built with
Spring Boot. With this module, pages are made in the admin and the site draws them on the server.

**The documentation is at <https://docs.aquila-cms.dev>;** this module's part begins at
[Pages](https://docs.aquila-cms.dev/pages/overview).

The other repositories:

- [`aquila-cms`](https://github.com/Aquila-Dev-HQ/aquila-cms): the platform, which this module builds on.
- [`aquila-design`](https://github.com/Aquila-Dev-HQ/aquila-design): the design system module.
- [`aquila-components`](https://github.com/Aquila-Dev-HQ/aquila-components): the components module, ready-made blocks for pages.
- [`aquila-cli`](https://github.com/Aquila-Dev-HQ/aquila-cli): the `aquila` command-line tool, which creates and runs sites.
- [`aquila-demo`](https://github.com/Aquila-Dev-HQ/aquila-demo): a complete site using the platform and the pages module.
- [`aquila-cms-docs`](https://github.com/Aquila-Dev-HQ/aquila-cms-docs): the source of the documentation site.

Licence: Apache License 2.0 (see [`LICENSE`](LICENSE)).

A content manager creates a page in the admin, picks a template, fills the template's slots with blocks (a banner,
some text) and publishes it. Visitors see it at `/{slug}`, drawn on the server with Thymeleaf, a template engine that
fills HTML files with data on the server. You write the template files and the blocks; the templates themselves are
made in the admin. The demo site (the `aquila-demo` repository) uses it: `templates/pages/content.html`, `HeroBlock`
and `LatestPostsData`.

## Adding it to a site

**Release 0.2.0 is on Maven Central**, built for the platform's release 0.1.0. A site adds one dependency:

```xml
<dependency>
  <groupId>dev.aquila-cms</groupId>
  <artifactId>aquila-page</artifactId>
  <version>0.2.0</version>
</dependency>
```

That is all the wiring. It brings `aquila-cms` and Thymeleaf with it, creates its own tables, and adds "Pages" and
"Templates" to the admin's sidebar. A page can't be saved without a template, and the module ships none, so the next
step is to make one:

- [Overview and installing](https://docs.aquila-cms.dev/pages/overview)
- [Templates](https://docs.aquila-cms.dev/pages/templates)
- [Blocks](https://docs.aquila-cms.dev/pages/blocks)
- [Loading data](https://docs.aquila-cms.dev/pages/loading-data)
- [URLs and the home page](https://docs.aquila-cms.dev/pages/urls)
- [Errors](https://docs.aquila-cms.dev/pages/errors)

## Building this module

The module is built against the release of the Aquila platform that `pom.xml` names, which Maven downloads. The
platform lives in the `aquila-cms` repository.

- **Build the module:** `mvn -q clean install`.
- **Against a platform checked out next to this repository**, for a change that is not released yet:
  `./build-with-platform.sh`. It installs the platform from `../aquila-cms` (or the folder in `AQUILA_CMS_DIR`) and
  then builds and installs this module. The module uses what was installed only when `pom.xml` names that version.
- **Which platform version** it builds against is `aquila.version` in `pom.xml`; the parent's version there has to be
  the same number.
- **The editors for the admin** are in `admin/` (Vue, built by Vite into the jar). `admin/plugin-api.d.ts` is a copy
  of the admin app's file of that name; copy it again when the admin app's changes.
