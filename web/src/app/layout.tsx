import type { Metadata } from 'next';
import './globals.css';
import Navbar from '@/components/Navbar';
import Footer from '@/components/Footer';
import { LanguageProvider } from '@/lib/i18n';

export const metadata: Metadata = {
  title: 'BFhotel Bangkok | จองห้องพักออนไลน์',
  description: 'โรงแรมบูติกหรูใจกลางกรุงเทพฯ พร้อมระบบจองห้องพักออนไลน์แบบเรียลไทม์และชำระเงิน PromptPay QR',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="th">
      <body className="flex min-h-screen flex-col font-sans antialiased selection:bg-gold-400/30 selection:text-navy-950">
        <LanguageProvider>
          <Navbar />
          <main className="flex-1">{children}</main>
          <Footer />
        </LanguageProvider>
      </body>
    </html>
  );
}
