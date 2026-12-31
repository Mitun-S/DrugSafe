<script>
  // One recall as one length: all packs reported, and how many of them went each step further.
  let { row } = $props()
  const steps = [['aside', 'set aside'], ['returned', 'returned'], ['destroyed', 'destroyed']]
  const part = (n) => `${row.held ? Math.min(100, (n / row.held) * 100) : 0}%`
</script>

<div class="band" role="img" aria-label="{row.held} packs held, {row.aside} set aside, {row.returned} returned, {row.destroyed} destroyed">
  {#each steps as [key]}<span class={key} style:width={part(row[key])}></span>{/each}
</div>
<p class="counts">
  <span><b>{row.held}</b> held</span>
  {#each steps as [key, word]}<span><i class={key}></i><b>{row[key]}</b> {word}</span>{/each}
</p>
