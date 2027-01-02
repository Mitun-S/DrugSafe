<script>
  import { can, heard, speak } from './listen.js'
  import { word } from './words.js'
  /** [text] is what the screen says, nothing more. Without a voice for the language there is no button. */
  let { text, tongue } = $props()
  let turn = $state(0)
  $effect(() => heard(() => turn++))
  const has = $derived((turn, can(tongue)))
</script>

{#if has}<button class="listen" onclick={() => speak(tongue, text)} aria-label={word(tongue, 'listen')}><svg viewBox="0 0 24 24" width="26" height="26" aria-hidden="true"><path fill="currentColor" d="M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 8v8a4.5 4.5 0 0 0 2.5-4zM14 3.2v2.1a7 7 0 0 1 0 13.4v2.1a9 9 0 0 0 0-17.6z" /></svg></button>{/if}

<style>
  .listen { flex: none; width: 3.25rem; padding: 0; border-radius: 50%; }
</style>
