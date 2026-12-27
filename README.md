# aquila-page

`aquila-page` is the pages module of Aquila CMS, a headless content management system for Java websites built with
Spring Boot. With this module, pages are made in the admin and the site draws them on the server.

The other repositories:

- [`aquila-cms`](https://github.com/Aquila-Dev-HQ/aquila-cms): the platform, which this module builds on.
- [`aquila-cli`](https://github.com/Aquila-Dev-HQ/aquila-cli): the `aquila` command-line tool, which creates and runs sites.
- [`aquila-demo`](https://github.com/Aquila-Dev-HQ/aquila-demo): a complete site using the platform and every module.
- [`aquila-cms-docs`](https://github.com/Aquila-Dev-HQ/aquila-cms-docs): the documentation site (only a starting point so far).

Licence: Apache License 2.0 (see [`LICENSE`](LICENSE)).

**Aquila is not published yet.** No release exists, so for now you build the packages from source: first `aquila-cms`, then
this repository, each with `mvn -q clean install` in its own folder.

A content manager creates a page in the admin, picks a template, fills the
template's slots with blocks (a banner, some text) and publishes it. Visitors see it at `/{slug}`, drawn on the server
with Thymeleaf, a template engine that fills HTML files with data on the server. You write the template files and the
blocks; the templates themselves are made in the admin. The demo site (the `aquila-demo` repository) uses it: `templates/pages/content.html`, `HeroBlock` and
`LatestPostsData`.

| Word | What it is | Where it is made |
|---|---|---|
| Template file | An HTML file in `templates/pages/` with slot tags in it | in code |
| Block | A piece of a page: a class with fields, and a view file | in code |
| Page controller | Optional: a class that loads data for the pages of a template | in code |
| Template | A name, a template file, perhaps a page controller, and the blocks each slot allows | in the admin |
| Page | A title, a template, and the blocks in its slots | in the admin |

## 1. Install it

**Not published yet:** Maven finds this package only after you have built it from source, as described above.

```xml
<dependency>
  <groupId>dev.aquila-cms</groupId>
  <artifactId>aquila-page</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

- **That is all the wiring.** It brings `aquila-cms` and Thymeleaf with it, creates its own tables (`aquila_page` and
  `aquila_page_template`), and adds "Pages" and "Templates" to the admin's sidebar.
- **Then make a template** (section 2). A page can't be saved without one, and the module ships none. It does ship one
  block, "Rich text".
- **To switch it off**, set `aquila.page.enabled=false`: no page type, no page URLs, no templates, and its migrations
  don't run (tables made earlier stay). It is also off when `aquila.cms.enabled=false`, and in an application that is
  not a servlet web application.
- **A site whose own classes build on the page can't switch it off that way.** With the module off, a site that replaces
  the page (section 10) or extends it (section 11) no longer starts: its class still points at a part of the module that
  isn't there. Take those classes out as well.

## 2. Setting up a template

**First the file**, `src/main/resources/templates/pages/content.html`:

```html
<!DOCTYPE html>
<html lang="en" xmlns:th="http://www.thymeleaf.org">
<head><title th:text="${page.title}">Page title</title></head>
<body>
  <h1 th:text="${page.title}">Page title</h1>
  <main><aquila:slot name="content"/></main>
</body>
</html>
```

`<aquila:slot name="content"/>` is where the page's blocks go: the content manager chooses them, and the module draws
them in the tag's place. A file can have several, with different names.

- **Every file under `templates/pages/` is offered**, subfolders included, by its view name: `pages/content`. Your
  other views never are. It follows `spring.thymeleaf.prefix` and `suffix` if you set them.
- **A slot's name** holds lower-case letters, digits and hyphens. A tag with any other name draws nothing.
- **The tag only works in a page's template file.** In a view of your own controllers, or in a block's view, it is an
  error that says so.
- **An empty slot writes nothing**, so put no wrapper around the tag that looks odd when empty.
- **Escaping.** `th:text` escapes, so a value is shown as text and never read as HTML; `th:utext` does not, and writes
  the value as HTML.

**Then the template, in the admin:** Templates, New.

1. **Name**: what the content manager picks, such as "Content Page".
2. **File**: `pages/content`. A hint appears: *This file has a slot "content" with no slot set up here.*
3. **Controller**: leave it empty, or choose one of your page controllers (section 5).
4. **Slots**: press Add. **Key** is the name in the file's tag, `content`. **Label** is the heading the content manager
   sees; without one it is the key.
5. **Blocks allowed in this slot**: press Add and choose a block. Give the row a **Name**, which is what the content
   manager sees ("Large banner"), and a **CSS class** for blocks added from it (`banner-lg`); both are optional. One
   block may have several rows, such as a large and a small banner. The order of the rows is the order of the content
   manager's "Add block" menu; drag them by the handle, or use Move up and Move down.
6. **Save.** A template has no draft: a change is live on all its pages at once.

- **The hints only warn.** They compare the keys you typed with the tags written in the file. Tags in a fragment that
  the file includes are not seen, so the hint for such a slot can be ignored.
- **Editing a row's name or class reaches the blocks already placed**, because a block remembers its row and not a
  copy of it. Removing a row and adding it again makes another row, which they don't know.
- **A template that a page uses can't be deleted**, not even when that page is in the trash:
  *Can't delete Content Page: 1 page refers to it.* Delete is permanent; there is no trash for templates.
- **Templates are not in the public API.**

**What the file gets:**

| Name | What it is |
|---|---|
| `page` | The page: `page.title` and the fields of your own class if you replaced it (section 10). It is always the live version, never an edit waiting to be published. |
| `pageUrls` | Page addresses. `th:href="@{${pageUrls.of(page)}}"` links to a page: `pageUrls.of` gives its path, and Thymeleaf's `@{...}` puts the context path (where the site is deployed) in front. `pageUrls.home()` is an `Optional` with the home page. |
| anything else | What the template's page controller added (section 5). |

- **Always build a page's address with `pageUrls`**, never as `'/' + slug`. The home page's address is `/`, and when
  pages get nested addresses one day, `pageUrls` is the only place that changes.
- **A link to the site's root is just `th:href="@{/}"`**, which includes the context path. It costs no query, and the
  home page, if there is one, answers there.

## 3. Writing a block

A block is a class and a view file. There is nothing to register:

```java
package com.mysite.blocks;                          // in or below the package of your @SpringBootApplication class

public class HeroBlock extends AquilaPageBlock {

    @CmsField @NotBlank @Size(max = 120)
    private String heading;

    @CmsField
    private MediaRef image;                          // an image from the media library

    @CmsField(type = CmsFieldType.RICH_TEXT) @Size(max = 20000)
    private String text;

    // public getters and setters
}
```

```html
<!-- src/main/resources/templates/blocks/hero.html: a piece of HTML, not a document -->
<h2 th:text="${block.heading}">Heading</h2>
<img th:if="${block.image}" th:src="${block.image.url}" th:alt="${block.image.altText}">
<th:block th:utext="${block.text}">Text</th:block>
```

"Hero" can now be chosen as a block when a slot is set up. On a page it is drawn inside an element that the module
writes: `<div class="block block-hero banner-lg">`, with the CSS class of its row at the end.

A block is **data, not a Spring bean and not an entity**: it has no table and no migration, and is stored as JSON inside
its page. The guide's section 3.12 ("A list
of records") says which fields such a class can have; a block is one of its *records*.

- **Every field is a `@CmsField`, or `transient`.** Any other field would lose its value at the next save, so it stops
  startup. A field that only holds something computed in `prepare` (section 5) must be `transient`, Java's own keyword
  for "not stored". The view doesn't see that field; hand the value to it with `context.put`.
- **The names come from the class.** `ImageGalleryBlock` is stored as `image-gallery`, labelled "Image gallery" and
  drawn by `blocks/image-gallery.html`. Another label goes in your messages file: `ImageGalleryBlock=Gallery`, and
  `ImageGalleryBlock.images=Pictures` for a field.
- **Before you rename a class, pin its stored name** with `@CmsRecord(name = "hero")`, or the pages that have such
  blocks no longer know them (section 6). The view file still follows the class: rename it too.
- **A block without a view file stops startup**, naming the file to create.
- **Two blocks can't have the same stored name**, wherever they are. Pinning gives one another name, but the view is
  found by the class's simple name, so two classes called `HeroBlock` would still share `blocks/hero.html`. Better
  rename one.
- **To change how a module's block looks**, make a file at the same path in your site: your
  `templates/blocks/rich-text.html` is used instead of the one in this module's jar.
- **With your own `spring.thymeleaf.prefix` or `suffix`**, block views are looked for there first, and then at
  `classpath:/templates/blocks/<name>.html`, where the module's are. That second look fails in one case: a site that has
  both a prefix of its own and a `StringTemplateResolver` without restrictions, which claims every view name.
- **A module that ships blocks** lists the classes in a `CmsRecordClasses` bean, as this one does for `RichTextBlock`.

## 4. What a block's view gets

| Name | What it is |
|---|---|
| `block` | The block's values, by field name, as a visitor may see them (below) |
| `page`, `pageUrls` | As in a template file (section 2) |
| what the block's own `prepare` put | Section 5. Other blocks don't see it |
| what the page controller added | The view sees the variables of the template file too |

- **`block` is a map in the shape of the public API**, not your Java object. An image is an object with `url`,
  `altText`, `width` and `height`; a link has `id`, `title` and `slug`; rich text is the cleaned HTML, so `th:utext`
  is right for it.
- **A link is null when its target is not published or in the trash.** To show something that visitors can't see through
  the public API, load it in `prepare` from the id on the block object.
- **A link to a page gets its address from `pageUrls`**, which accepts the link itself. With a field
  `LinkRef<AbstractPage> link`:

```html
<a th:if="${block.link}" th:href="@{${pageUrls.of(block.link)}}" th:text="${block.label}">Read more</a>
```

  `pageUrls.of` returns null for a page that is not published.
- **A forgotten `put` can go unnoticed.** If a block's view uses `${posts}` and the block didn't put it, a variable
  `posts` of the page controller is shown instead. Give the variables of blocks names of their own.

## 5. Loading data: page controllers and a block's `prepare`

**For the whole page: a page controller.** It is a Spring bean, so `@Component` registers it and the constructor
receives what it asks for (constructor injection):

```java
@Component
public class BlogFooterData extends AquilaPageController {

    private final BlogPostRepository posts;

    public BlogFooterData(BlogPostRepository posts) { this.posts = posts; }

    @Override
    public void prepare(AbstractPage page, Model model) {
        model.addAttribute("latestPosts", posts.findLatest(3));
    }
}
```

`Model` is Spring's `org.springframework.ui.Model`, not Aquila's: the named values that Spring MVC hands to the view,
so `latestPosts` is `${latestPosts}` there. `BlogPostRepository` is a repository of yours.

- **It runs for the templates that chose it** as their Controller, before each drawing of a page.
- **The dropdown shows** the class name in words, "Blog Footer Data"; override `name()` for another label.
- **A template stores `blog-footer-data`.** After renaming the class, choose it again on those templates; until then
  their pages are drawn without its data.
- **No two page controllers may share a class name**, even in different packages.

**For one block: its own `prepare`.**

```java
public class LatestPostsBlock extends AquilaPageBlock {

    @CmsField @Min(1) @Max(12)
    private int count = 3;

    @Override
    protected void prepare(BlockContext context) {
        context.put("posts", context.bean(BlogPostRepository.class).findLatest(count));
    }
    // getter and setter
}
```

- **`context.bean(...)`** fetches a Spring bean (an object that Spring creates and manages). A block is made from
  stored data, so nothing can be injected into it. `context.page()` is the page being drawn.
- **`context.put(...)`** gives this block's view a variable. The names `block`, `page` and `pageUrls` are taken; using
  one fails the page.

**Both run in one read-only transaction**, the page controller first and then the blocks in the page's order. They may
query whatever they like, but not save.

**Lazy relations.** The views are drawn after that transaction has ended. With `spring.jpa.open-in-view=false`, a lazy
relation that nothing has read by then can't be loaded any more, and the page answers 500
(`LazyInitializationException`). Load it in `prepare`, with a `join fetch` in the query or with
`Hibernate.initialize(post.getAuthor())`. Boot's default is `true`, which keeps the database session open for the whole
request and hides the problem.

## 6. Blocks on a page

In the page form the content manager picks the template, and each of its slots appears with an "Add block" menu.
Choosing one opens a dialog with the block's fields. Blocks are reordered within their slot by dragging or with Move
up and Move down. They are part of the page: nothing is stored before the page is saved, nor live before it is
published.

A block remembers the key of its slot and the row it was added from. So this is what happens when something changes
later:

| Situation | Live page | Page form |
|---|---|---|
| Its row was removed from the slot | Drawn, without the row's CSS class | Marked "No longer offered in this slot"; can be edited and removed |
| Its row's name or class was changed | Follows the row | Follows the row |
| Its slot is not set up in the page's template (another template was chosen, or the slot was removed) | Not drawn | Listed under "Not shown by this template"; can be edited and removed; kept on save |
| Its class has gone from the code | Skipped | "Unknown type"; can only be removed |
| The file has the tag, but the template has no such slot | Nothing is drawn there | The slot isn't listed; the template's form has a hint |

- **Choosing another template loses nothing.** Blocks whose slot key exists in the new template stay in that slot; the
  others are back when the old template is chosen again.
- **A page in the trash** lists its blocks, but they can't be opened until the page is restored.
- **In the public API** a page has `blocks`, one list in order, each with its `_type`, `_id`, `slot`, `source` (the
  row's id) and fields. The template is left out, and so are the names and CSS classes of its rows.

## 7. Page URLs, and what wins over a page

A published page that is not in the trash answers `GET` and `HEAD` at `/{slug}`. Everything else about the URL space
stays yours:

- **Your own routes win.** A controller, a view controller (`addViewControllers`) or a functional route on the same path
  is used and the page is never shown, without an error. So does everything under `/cms`; a page with the slug `cms` is
  never served.
- **A page is asked for almost last**, after all your routes and before static files, so it only gets addresses that
  none of your routes took. It steps aside when there is no such page: `/favicon.ico` and `/robots.txt` are still
  served, and an unknown address, a draft or a trashed page gives the site's ordinary 404.
- **One static file can be hidden:** a file *without an extension*, such as `static/about`, if a published page has that
  slug. A name with a dot can't be a slug.
- **The address must be exact**, as with a `@GetMapping`: `/About` and `/about/` are not `/about` and give a 404.
- **Your interceptors run for pages too** (the code around a request that you register in a `WebMvcConfigurer`), and so
  does your `@ControllerAdvice`.
- **Security is yours.** The module adds no rules: page URLs fall under your own `SecurityFilterChain`. If your site
  asks for a login everywhere, visitors get a 401 or your login page until you open the page URLs:

```java
http.authorizeHttpRequests(auth -> auth
        .requestMatchers("/account", "/orders").authenticated()    // your own one-segment routes, first
        .requestMatchers(HttpMethod.GET, "/*").permitAll()         // "/" and every /{slug}
        .requestMatchers(HttpMethod.HEAD, "/*").permitAll()        // the same without a body, as link checkers ask
        .anyRequest().authenticated());
```

  `"/*"` matches one path segment, so it also opens **every one-segment GET and HEAD route of your own**. Name the
  private ones before it: the first rule that matches decides. The demo site needs nothing, since it allows everything
  except posting a note.
- **The JSON API has pages too.** A page is a `Publishable` type, so published pages are public at
  `/cms/api/content/page`, with their blocks (section 6) and "Home page?" value.

## 8. The home page

A page with **"Home page?"** ticked (a switch in the page form) answers at `/`, whatever its slug is, once it is
published. Its own `/{slug}` then redirects to `/` (302, so browsers don't remember it).

**The tick moves when a ticked page goes live**, and only then: when you publish a draft that has it, or publish an edit
that adds it.

- **Every other published page loses it** at that moment, in the same transaction, in the trash or not. It is also taken
  out of that page's unpublished edit, so publishing that edit later doesn't take the home page back.
- **A tick on a draft, or in an unpublished edit of another page, does nothing yet** and is left alone. When that page
  is published, it wins. The page published last is the home page.
- **Unpublishing or trashing the home page leaves none.** Nothing is chosen for you; `/` is your site's again. Restoring
  it from the trash makes it the home page again, unless another ticked page was published meanwhile.
- **Publishing a page that is in the trash moves nothing**, since nobody can visit it.
- **Known limit:** if a ticked page is published *while it is in the trash* and restored later, two pages are ticked.
  `/` then shows the one whose first publish date is latest, until a ticked page is published again.

**What wins at `/`:**

| Your site has | With a ticked, published page | Without |
|---|---|---|
| a controller or view controller on `/` | your route; **the page can't be seen at all**, because its slug redirects to `/` | your route |
| a welcome page (`static/index.html`) | the page | the welcome page |
| nothing on `/` | the page | 404 |

So on a site whose Vue app is `static/index.html`, like the demo site, **ticking a page replaces the Vue app at `/`**.

## 9. When a page can't be drawn

- **Other pages keep working.** If a page controller or a block's `prepare` throws, or a view fails while it is drawn,
  that page answers 500 and the log has an ERROR line with the page's id and slug, and the block or the template.
- **Visitors never get half a page.** A page is drawn into memory first and sent when it is finished.
  Boot's default for your other Thymeleaf views is to send while drawing; that is left as it is.
- **Your `@ExceptionHandler` methods** see what `prepare` threw, unchanged.

Section 12 lists the messages.

## 10. Replacing the page

To put your own columns on the page itself, write an entity that extends `AbstractPage` (guide 3.10 explains the
rule). It is still the content type `page`, at the same URLs:

```java
@Entity
@Table(name = "site_page")
public class SitePage extends AbstractPage {

    @CmsField
    private String heroColour;
    // getter and setter
}
```

Your table needs **every column of the base**, plus your own:

```sql
create table site_page (
    id bigint generated by default as identity primary key,   -- Model
    created_at timestamp(6) with time zone not null,
    updated_at timestamp(6) with time zone not null,
    slug varchar(100),                                        -- Publication
    status varchar(16) not null,
    published_at timestamp(6) with time zone,
    deleted_at timestamp(6) with time zone,                   -- SoftDeletion
    title varchar(200) not null,                              -- AbstractPage
    template_id bigint not null,                              -- no foreign key, see below
    blocks varchar(1000000),
    home_page boolean not null default false,
    hero_colour varchar(255),                                 -- yours
    constraint uq_site_page_slug unique (slug)
);
```

- **`template_id` can't have a foreign key** to `aquila_page_template` here. On a new database your migrations run
  before the module's, so that table doesn't exist yet. The CMS itself refuses to delete a template that is in use;
  only SQL that you run by hand is not stopped.
- **In a view** the field is just `${page.heroColour}`. In a `prepare`, cast: `(SitePage) page`.
- **Labels** follow your class: `SitePage`, `SitePage.title`. For the module's own page the keys are `DefaultPage`,
  `DefaultPage.title`, `DefaultPage.homePage` (guide 3.8).
- **The module's `aquila_page` table still exists**, empty. If you replace the page after you have pages, moving the
  rows is your migration (guide 3.10, "Switching later").

## 11. Extending the page

To add fields and keep the module's page, use `@Extends(AbstractPage.class)` (guide 3.9). The `PageSeo` class and its
`page_seo` table shown there work as they are: its fields appear in the page form as a section of their own. Name the
base, not `DefaultPage`, so that it survives a replacement.

The extension is not part of `page` in the view. Fetch it in a page controller, which runs in the transaction that
needs. `EntityRegistry` (`dev.aquilacms.core`) is a bean, so ask for it in the constructor:

```java
@Override
public void prepare(AbstractPage page, Model model) {
    model.addAttribute("seo", entityRegistry.extensionOf(page, PageSeo.class).orElse(null));
}
```

The entities of both examples are in `src/test/java/com/example/pageapp/` (`replaced` and `extended`), with their tables
in `src/test/resources/db/migration/V1__site_tables.sql`.

## 12. Errors and warnings

**At startup.** These are mistakes in code, so the site doesn't start:

| Message (shortened) | Meaning and fix |
|---|---|
| `Page block B has no view file; create L` | Create the file L (section 3). |
| `Two record classes have the name 'N': A and B` | Two blocks have one stored name. Rename one of the classes. |
| `B.f: this field of a record class would not be stored` | Add `@CmsField` to the field, or make it `transient` (section 3). |
| `Two page controllers have the stored name "K": A and B` | Rename one of the classes. If both are a `@Component` with the same class name, Spring stops first, with a `ConflictingBeanDefinitionException`; the fix is the same. |
| `The page controller C is registered as two beans` | For example a `@Component` that a `@Bean` method returns as well. Remove one. |
| `Page controller C is an anonymous class, so it has no name to store` | Make it a named class. |

The guide's section 3.11 has the CMS's own messages, also about the fields of a block.

**While running.** A template is made in the admin, so a mistake in one can't stop the site from starting:

| Situation | What happens |
|---|---|
| A template's file has gone | Its pages answer 500, with an ERROR in the log: `Page 3 ("about") uses the template "T", whose file "F" does not exist`. The template can't be saved until another file is chosen (`must be one of: ...`). |
| A template's controller has gone | Its pages are drawn without its data, with a WARN each time: `... whose controller "K" does not exist; the page is drawn without its data`. The template can't be saved until another is chosen or the field is cleared. |
| A page controller throws | 500; ERROR: `Page 3 ("about") could not be prepared by the controller "K" of its template "T"`. |
| A block's `prepare` throws | 500; ERROR: `Page 3 ("about"): the block "hero" (id) could not be prepared`. |
| A block's view fails | 500; ERROR: `Page 3 ("about"): the block "hero" (id) could not be drawn`. |
| The template file fails | 500; ERROR: `Page 3 ("about") could not be drawn by its template "T"`. |
| A block's class has gone | The block is skipped on the page and marked in the page form (section 6). |
| A slot is only in the file, or only in the template | Nothing is drawn for it. The template's form has a hint. |
| There is no template yet | The page form has none to pick, so no page can be saved. Make one (section 2). |

## 13. Also worth knowing

- **"The guide"** above is `docs/using-aquila-cms.md` in the `aquila-cms` repository. Its section 15 explains the
  mechanisms this module is built from (its migrations, its editors in the admin, selects whose choices come from code,
  the home page rule).
- **Ticking a home page replaces your welcome page.** A published page with "Home page?" ticked is served at `/`
  instead of `static/index.html`, so on a site whose Vue app lives there the app is no longer at `/`. A controller of
  yours on `/` still wins, and then the ticked page can't be seen at all (section 8).
- **Page URLs follow your security rules.** A site that asks for a login everywhere has to open them itself (section 7).
- **`@EntityScan`.** If your site declares one, it must include `dev.aquilacms.page` (and `dev.aquilacms.cms`).
- **Migrations.** The module runs its own after the CMS's and before Hibernate, with its own history table,
  `aquila_page_flyway_history` (`AQUILA_PAGE_FLYWAY_HISTORY` on H2). Its PostgreSQL migration has never run: the test
  for it needs Docker and is skipped without it.
- **Admin API.** `GET /cms/api/admin/page/template-files` (admin session) returns the template files with the slot
  tags in each, `[{view, slots}]`, ordered by view name. Templates themselves are items of the type `page-template`.

## 14. Building this module

The module is built against the Aquila platform, which lives in the `aquila-cms` repository. Maven takes the platform
from your local repository (`~/.m2`), so build and install the platform first.

- **Everything in one go:** `./build-with-platform.sh`. It installs the platform from `../aquila-cms` (or the folder in
  `AQUILA_CMS_DIR`) and then builds and installs this module. Use it after any change to the platform.
- **Only this module**, when the platform is already installed: `mvn -q clean install`.
- **Which platform version** it builds against is `aquila.version` in `pom.xml`; the parent's version there has to be
  the same number.
- **The editors for the admin** are in `admin/` (Vue, built by Vite into the jar). `admin/plugin-api.d.ts` is a copy
  of the admin app's file of that name; copy it again when the admin app's changes.
