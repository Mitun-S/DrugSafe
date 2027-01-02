<script module>
  // The icons of the Android app, drawn from the same files.
  const files = import.meta.glob('../../app/src/main/res/drawable/ic_*.xml', { query: '?raw', import: 'default', eager: true })
  const icons = Object.fromEntries(Object.entries(files).map(([path, xml]) => [path.match(/ic_(\w+)\.xml$/)[1], { size: xml.match(/viewportHeight="(\d+)/)[1], lines: [...xml.matchAll(/pathData="([^"]+)"/g)].map((m) => m[1]) }]))
</script>

<script>
  let { name } = $props()
</script>

<svg viewBox="0 0 {icons[name].size} {icons[name].size}" aria-hidden="true">{#each icons[name].lines as d}<path {d} />{/each}</svg>

<style>
  svg { flex: none; width: 1.7rem; height: 1.7rem; fill: currentColor; }
</style>
