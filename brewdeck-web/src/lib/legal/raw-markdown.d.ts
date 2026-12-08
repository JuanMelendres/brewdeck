/** `?raw` Markdown imports resolve to the file's text (Turbopack rule in `next.config.ts`; native in Vite). */
declare module '*.md?raw' {
  const content: string;
  export default content;
}
