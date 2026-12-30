export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        navy: { 800: '#14213d', 900: '#0b1324', 950: '#060a14' },
        gold: { 400: '#d4af37', 500: '#b89228', 600: '#96721e' },
      },
      fontFamily: {
        sans: ['"LINE Seed Sans TH"', 'system-ui', '-apple-system', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
