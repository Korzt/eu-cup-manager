/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        pitch: '#2d8a4e',
        'pitch-dark': '#1e6b3a',
      }
    },
  },
  plugins: [],
}
