# Reference media provenance

The user supplied `C:\Users\priya\Downloads\digital-zoo-management-main.zip` on 9 November 2026. Its code and sample data were inspected as reference material. Its environment files, credentials, accounts and initialization scripts were excluded from the integration.

## Supplied photographs

| Original upload | Local asset | Placement |
| --- | --- | --- |
| `image-1773828662006-772598391.webp` | `lion.webp` | Wildlife collage and Simba's demo profile |
| `image-1773828650144-703738686.jpg` | `elephant.jpg` | Wildlife collage and Jumbo's demo profile |
| `image-1773828636186-482800106.webp` | `parrot.webp` | Wildlife collage |

The bytes are preserved in `frontend/public/reference` and `backend/src/main/resources/reference/media`. Polly's reference record describes a scarlet macaw, while the supplied photograph shows a green parrot. It remains a general wildlife image. Other animals use an explicit photo placeholder until the operator uploads suitable media. Uploaded animal photos take precedence over bundled demo photos.

The archive contains no video files. Animal/habitat playback supports operator-supplied MP4/WebM files, with a 25 MiB limit, explicit controls and deferred loading. Automated transport tests use a synthetic container-header fixture. Actual footage and codec playback need an operator-supplied clip.

## World map

The local `frontend/public/reference/world-land.geojson` comes from Natural Earth's 1-to-110-million land dataset. Natural Earth releases its map data into the public domain. The page also includes visible attribution. [Natural Earth terms](https://www.naturalearthdata.com/about/terms-of-use/), [dataset source](https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_110m_land.geojson).

Country-centre coordinates come from the supplied reference project's literal coordinate catalogue. The map uses these centres for explicitly recorded origin countries. It conveys geographic origin at country level. It is independent of the zoo's logical landmark/walkway plan.
