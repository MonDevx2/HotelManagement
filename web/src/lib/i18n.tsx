'use client';

import React, { createContext, useContext, useEffect, useState } from 'react';

export type Lang = 'th' | 'en';

interface LangContextValue {
  lang: Lang;
  setLang: (l: Lang) => void;
  toggleLang: () => void;
}

const LangContext = createContext<LangContextValue>({
  lang: 'th',
  setLang: () => {},
  toggleLang: () => {},
});

export function LanguageProvider({ children }: { children: React.ReactNode }) {
  const [lang, setLangState] = useState<Lang>('th');

  useEffect(() => {
    try {
      const params = new URLSearchParams(window.location.search);
      const q = params.get('lang');
      if (q === 'en' || q === 'th') {
        setLangState(q);
        localStorage.setItem('bfhotel_lang', q);
        return;
      }
      const saved = localStorage.getItem('bfhotel_lang');
      if (saved === 'en' || saved === 'th') setLangState(saved);
    } catch {
      // ignore storage errors
    }
  }, []);

  const setLang = (l: Lang) => {
    setLangState(l);
    try {
      localStorage.setItem('bfhotel_lang', l);
      document.documentElement.lang = l;
    } catch {
      // ignore
    }
  };

  const toggleLang = () => setLang(lang === 'th' ? 'en' : 'th');

  return (
    <LangContext.Provider value={{ lang, setLang, toggleLang }}>
      {children}
    </LangContext.Provider>
  );
}

export function useLang() {
  return useContext(LangContext);
}

export const T = {
  th: {
    navHome: 'หน้าแรก',
    navRooms: 'ห้องพัก',
    navBook: 'จองห้องพัก',
    navLookup: 'ตรวจสอบการจอง',
    navBookNow: 'จองเลย',
    heroBadge: 'โรงแรมบูติกหรูระดับ 5 ดาว · กรุงเทพมหานคร',
    heroTitle1: 'สัมผัสประสบการณ์การพักผ่อน',
    heroTitle2: 'เหนือระดับที่ BFhotel',
    heroDesc: 'ห้องพักดีไซน์หรูใจกลางสุขุมวิท จองตรงผ่านเว็บไซต์รับราคาพิเศษ พร้อมยืนยันรหัสการจองและชำระด้วย PromptPay QR ทันที',
    heroCta: 'จองห้องพักตอนนี้',
    heroLookup: 'ตรวจสอบการจอง',
    checkIn: 'วันเช็คอิน',
    checkOut: 'วันเช็คเอาท์',
    guests: 'จำนวนผู้เข้าพัก',
    guestUnit: 'ท่าน',
    searchRooms: 'ค้นหาห้องว่าง',
    roomsTag: 'ACCOMMODATIONS',
    roomsTitle: 'ห้องพักและห้องสวีท',
    viewAllRooms: 'ดูห้องพักทั้งหมด',
    startingNight: 'เริ่มต้นต่อคืน',
    bookThisRoom: 'จองห้องนี้',
    facilitiesTag: 'FACILITIES',
    facilitiesTitle: 'สิ่งอำนวยความสะดวกครบครัน',
    sqm: 'ตร.ม.',
    adults: 'ผู้ใหญ่',
    children: 'เด็ก',
    roomsPageTitle: 'ห้องพักและห้องสวีททั้งหมด',
    roomsPageDesc: 'เลือกห้องพักที่เหมาะกับสไตล์การพักผ่อนของคุณ ราคาไม่รวมภาษีมูลค่าเพิ่ม 7%',
    selectRoom: 'เลือกห้องนี้',
    bookTag: 'ONLINE RESERVATION',
    bookTitle: 'จองห้องพักออนไลน์',
    step1: '1. เลือกห้องพักและวันที่เข้าพัก',
    step2: '2. ข้อมูลผู้เข้าพัก',
    roomType: 'ประเภทห้องพัก',
    firstName: 'ชื่อจริง *',
    lastName: 'นามสกุล *',
    phone: 'เบอร์โทรศัพท์ *',
    email: 'อีเมล',
    idNumber: 'เลขบัตรประชาชน / พาสปอร์ต (ถ้ามี)',
    specialReq: 'คำขอพิเศษ',
    promoLabel: 'โค้ดส่วนลด (เช่น WELCOME10, BF500)',
    applyPromo: 'ใช้โค้ด',
    clearPromo: 'ล้างโค้ด',
    summaryTitle: 'สรุปค่าใช้จ่าย',
    nightlyAvg: 'ราคาเฉลี่ยต่อคืน',
    nightsLabel: 'จำนวนคืน',
    nightUnit: 'คืน',
    roomSubtotal: 'ค่าห้องพักรวม',
    seasonalAdj: 'ปรับราคาช่วงเทศกาล',
    discount: 'ส่วนลดโปรโมชัน',
    vat: 'ภาษีมูลค่าเพิ่ม 7%',
    netTotal: 'ยอดสุทธิ',
    soldOutBtn: 'ห้องเต็มในช่วงวันที่เลือก',
    confirmBtn: 'ยืนยันการจองห้องพัก',
    payNote: 'หลังยืนยันการจอง สามารถสแกน PromptPay QR และแนบสลิปได้ทันที หรือชำระที่เคาน์เตอร์ในวันเช็คอิน',
    depositLabel: 'มัดจำ',
    depositNote: 'หลังกดจอง เราจะกันห้องไว้ให้ กรุณาโอนมัดจำและแนบสลิปภายใน {hours} ชั่วโมงหรือภายในวันเช็คอิน แล้วแต่ว่าเวลาใดถึงก่อน การจองจะยืนยันเมื่อพนักงานตรวจสลิปแล้ว',
    heldSuccess: 'กันห้องไว้ให้แล้ว รอชำระมัดจำ',
    bookedSuccess: 'จองห้องพักสำเร็จ!',
    bookedHint: 'กรุณาบันทึกรหัสการจองด้านล่างสำหรับใช้เช็คอินและตรวจสอบสถานะ',
    printConfirm: 'พิมพ์ใบยืนยันการจอง',
    lookupTag: 'MANAGE BOOKING',
    lookupTitle: 'ตรวจสอบสถานะการจอง',
    lookupDesc: 'กรอกรหัสการจอง (เช่น BF-202601) และเบอร์โทรที่ใช้จอง เพื่อตรวจสอบรายละเอียด ชำระเงินด้วย PromptPay QR หรือแนบสลิป',
    lookupCode: 'รหัสการจอง *',
    lookupPhone: 'เบอร์โทรศัพท์ที่ใช้จอง',
    searchBtn: 'ค้นหา',
    searching: 'กำลังค้นหา...',
    totalAmt: 'ยอดรวมทั้งสิ้น (รวม VAT 7%)',
    paidAmt: 'ชำระแล้ว',
    balanceDue: 'ยอดคงค้างชำระ',
    roomNo: 'หมายเลขห้อง',
    pendingAssign: 'รอจัดสรร',
    footerDesc: 'โรงแรมบูติกหรูใจกลางกรุงเทพฯ เชื่อมต่อทุกไลฟ์สไตล์ พร้อมระบบจองออนไลน์แบบเรียลไทม์ เชื่อมต่อกับแอป Front Desk (Rust + Tauri) และ Spring Boot 4 API',
    footerMenu: 'เมนูหลัก',
    footerContact: 'ติดต่อเรา',
    footerAddress: '888 ถนนสุขุมวิท เขตวัฒนา กรุงเทพฯ 10110',
    footerHours: 'เช็คอิน 14:00 น. / เช็คเอาท์ 12:00 น.',
    qrTitle: 'ชำระเงินผ่าน PromptPay QR',
    qrDesc: 'สแกน QR Code ด้านล่างด้วยแอปธนาคารใดก็ได้ แล้วอัปโหลดสลิปเพื่อยืนยันยอด',
    qrSlipLabel: 'แนบรูปสลิปการโอนเงิน (PNG / JPG)',
    qrSubmitSlip: 'ส่งสลิปยืนยันการชำระเงิน',
    qrSlipSuccess: 'ส่งสลิปเรียบร้อยแล้ว! รอพนักงาน Front Desk ตรวจสอบ',
    qrPendingNote: 'ยอดจะถูกตัดเมื่อเจ้าหน้าที่ตรวจสอบสลิปสำเร็จ',
  },
  en: {
    navHome: 'Home',
    navRooms: 'Rooms',
    navBook: 'Book Now',
    navLookup: 'My Booking',
    navBookNow: 'Reserve',
    heroBadge: '5-Star Boutique Luxury Hotel · Bangkok',
    heroTitle1: 'Experience Timeless Luxury',
    heroTitle2: 'at BFhotel Bangkok',
    heroDesc: 'Contemporary suites in the heart of Sukhumvit. Book direct for dynamic best rates, instant confirmation codes, and seamless PromptPay QR payment.',
    heroCta: 'Book Your Stay',
    heroLookup: 'Manage Booking',
    checkIn: 'Check-in Date',
    checkOut: 'Check-out Date',
    guests: 'Guests',
    guestUnit: 'Guests',
    searchRooms: 'Check Availability',
    roomsTag: 'ACCOMMODATIONS',
    roomsTitle: 'Rooms & Suites',
    viewAllRooms: 'View All Rooms',
    startingNight: 'Starting per night',
    bookThisRoom: 'Book Room',
    facilitiesTag: 'FACILITIES',
    facilitiesTitle: 'World-Class Amenities',
    sqm: 'sqm',
    adults: 'Adults',
    children: 'Children',
    roomsPageTitle: 'All Rooms & Suites',
    roomsPageDesc: 'Choose the suite that suits your journey. Rates exclude 7% VAT.',
    selectRoom: 'Select Room',
    bookTag: 'ONLINE RESERVATION',
    bookTitle: 'Online Room Reservation',
    step1: '1. Select Room & Dates',
    step2: '2. Guest Information',
    roomType: 'Room Type',
    firstName: 'First Name *',
    lastName: 'Last Name *',
    phone: 'Phone Number *',
    email: 'Email',
    idNumber: 'National ID / Passport (Optional)',
    specialReq: 'Special Requests',
    promoLabel: 'Promo Code (e.g. WELCOME10, BF500)',
    applyPromo: 'Apply',
    clearPromo: 'Clear',
    summaryTitle: 'Price Summary',
    nightlyAvg: 'Avg. Nightly Rate',
    nightsLabel: 'Length of Stay',
    nightUnit: 'nights',
    roomSubtotal: 'Room Subtotal',
    seasonalAdj: 'Seasonal Rate Adjustment',
    discount: 'Promo Discount',
    vat: 'VAT 7%',
    netTotal: 'Total Amount',
    soldOutBtn: 'Sold Out for Selected Dates',
    confirmBtn: 'Confirm Reservation',
    payNote: 'After confirming, scan PromptPay QR & upload your transfer slip right away, or pay at the Front Desk upon check-in.',
    depositLabel: 'Deposit',
    depositNote: 'We hold the room once you book. Please transfer the deposit and upload your slip within {hours} hours, or by the end of your check-in day if that is sooner. The booking is confirmed when our staff verify the slip.',
    heldSuccess: 'Room held, awaiting your deposit',
    bookedSuccess: 'Reservation Confirmed!',
    bookedHint: 'Please save your confirmation code below for check-in and booking lookup.',
    printConfirm: 'Print Confirmation',
    lookupTag: 'MANAGE BOOKING',
    lookupTitle: 'Check Reservation Status',
    lookupDesc: 'Enter your confirmation code (e.g. BF-202601) and the phone number you booked with to view stay details, scan PromptPay QR, or upload a payment slip.',
    lookupCode: 'Confirmation Code *',
    lookupPhone: 'Phone Used for Booking',
    searchBtn: 'Search',
    searching: 'Searching...',
    totalAmt: 'Total (incl. 7% VAT)',
    paidAmt: 'Paid',
    balanceDue: 'Balance Due',
    roomNo: 'Room No.',
    pendingAssign: 'Assigned at check-in',
    footerDesc: 'Luxury boutique hotel in central Bangkok with real-time online booking connected directly to our Rust + Tauri Front Desk PMS and Spring Boot 4 API.',
    footerMenu: 'Navigation',
    footerContact: 'Contact Us',
    footerAddress: '888 Sukhumvit Rd, Watthana, Bangkok 10110',
    footerHours: 'Check-in 14:00 / Check-out 12:00',
    qrTitle: 'Pay via PromptPay QR',
    qrDesc: 'Scan the QR code below with any Thai banking app, then upload your e-slip to confirm payment.',
    qrSlipLabel: 'Upload Transfer Slip (PNG / JPG)',
    qrSubmitSlip: 'Submit Payment Slip',
    qrSlipSuccess: 'Slip uploaded! Awaiting Front Desk verification.',
    qrPendingNote: 'Your balance updates once our Front Desk verifies the slip.',
  },
};
