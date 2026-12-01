# Backend package convention

Root package: `vn.motoshop`. New files follow the layer structure used by eshop:

- `entity`: JPA entities and persistence enums.
- `repository`: JPA repositories; never nest Mongo repositories here.
- `document`: MongoDB documents.
- `mongo`: Spring Data MongoDB repositories.
- `service`, `dto`, `exception`, `security`, `config`: corresponding application layers.
- `api`, `api/admin`: REST controllers.
- `controller`, `controller/admin`: Spring MVC controllers returning Thymeleaf templates (migration from React, authorized by user).
- `cart`: only cart-specific classes when needed.
- All tracking, recommendation and AI classes follow the same layers above. Do not create feature packages such as `tracking/service`, `recommendation` or `ai/chat`.
- Service helpers, advisors, tools, schedulers and publishers belong to `service`; property/configuration and seed classes belong to `config`; filters/guards/rate limiters belong to `security`; custom Mongo persistence adapters belong to `mongo`.
- Test packages mirror these layers.

Keep JPA repository scanning at `vn.motoshop.repository` and Mongo repository scanning at `vn.motoshop.mongo`. The packages must not overlap.

Package refactors must update production and test references, including static/wildcard imports and configuration strings. Do not change business behavior as part of a package-only refactor. Report actual executed test counts and skipped tests separately.

# Java style matching the teaching sample

- Use explicit local variable types in production and tests; do not introduce `var`.
- Bind Thymeleaf input with JavaBean forms in `dto` (private fields, getter/setter, no-argument constructor and Bean Validation). Pass the same JavaBean form to services when the fields are identical; do not add a duplicate Request record. Keep adapters only for distinct JSON contracts or parsed product fields.
- Use descriptive domain names (product, productDetails, userId, orderItem, etc.). Preserve HTTP parameter names explicitly when renaming Java parameters.
- Prefer ordinary for/while loops for collection mapping, filtering, grouping and totals. Keep Spring Security DSL lambdas and actual chat/database streaming APIs where required by the framework.
- Keep existing business invariants, security, JSON contracts, SQL/Mongo allocation and migration history when simplifying syntax.
