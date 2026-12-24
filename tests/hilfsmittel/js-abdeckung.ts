import MCR from 'monocart-coverage-reports';

// Misst nur eigenes JavaScript aus public/js, keine Fremdbibliotheken (*.min.js).
export const jsAbdeckung = () => MCR({
  name: 'Einkauf JavaScript',
  outputDir: './build/abdeckung/js',
  reports: ['v8', 'json-summary'],
  logging: 'error',
  entryFilter: (eintrag: { url: string }) => /\/js\/(?!.*\.min\.js)[^/]+\.js/.test(eintrag.url),
  sourcePath: (pfad: string) => pfad.replace(/^.*?js\//, 'public/js/').replace(/[?-]v=\d+$/, ''),
});
