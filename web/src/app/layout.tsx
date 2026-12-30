import type { Metadata } from 'next';
import './globals.css';
import Navbar from '@/components/Navbar';
import Footer from '@/components/Footer';

export const metadata: Metadata = {
  title: 'Grand Aurora Hotel Bangkok | จองห้องพักออนไลน์',
  description: 'โรงแรมบูติกหรูใจกลางกรุงเทพฯ พร้อมระบบจองห้องพักออนไลน์แบบเรียลไทม์',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="th">
      <body className="flex min-h-screen flex-col font-sans antialiased selection:bg-gold-400/30 selection:text-navy-950">
        <Navbar />
        <main className="flex-1">{children}</main>
        <Footer />
      </body>
    </html>
  );
}
