import type { Config } from 'tailwindcss';

const config: Config = {
  content: ['./src/**/*.{js,ts,jsx,tsx,mdx}'],
  theme: {
    extend: {
      colors: {
        gold: {
          50: '#fbf8ee',
          100: '#f5eccd',
          400: '#d4af37',
          500: '#b89228',
          600: '#96721e',
        },
        navy: {
          800: '#14213d',
          900: '#0b1324',
          950: '#060a14',
        },
      },
      fontFamily: {
        sans: ['"LINE Seed Sans TH"', 'system-ui', '-apple-system', 'sans-serif'],
      },
    },
  },
  plugins: [],
};

export default config;
