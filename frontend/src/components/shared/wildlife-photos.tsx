export function WildlifePhotos() {
  return <div className="wildlife-photos" aria-label="Wildlife from the reference collection">
    <img className="wildlife-main" src="/reference/lion.webp" alt="A lion resting in golden light" decoding="async" />
    <img src="/reference/elephant.jpg" alt="An elephant walking across grassland" loading="lazy" decoding="async" />
    <img src="/reference/parrot.webp" alt="A green parrot perched on a branch" loading="lazy" decoding="async" />
  </div>;
}
