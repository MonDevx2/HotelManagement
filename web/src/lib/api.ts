export const API_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080';

export interface RoomType {
  id: number;
  code: string;
  name: string;
  nameEn: string;
  description: string;
  basePrice: number;
  maxAdults: number;
  maxChildren: number;
  sizeSqm: number;
  bedType: string;
  imageUrl: string;
  amenitiesJson: string;
}

export interface AvailabilityItem {
  roomType: RoomType;
  nights: number;
  totalRooms: number;
  availableRooms: number;
  averageNightlyRate?: number;
  seasonalAdjustment?: number;
  appliedSeasons?: string[];
  roomSubtotal: number;
  taxAmount: number;
  totalEstimate: number;
}

export interface PricingQuote {
  roomTypeId: number;
  roomTypeName: string;
  nights: number;
  baseNightlyRate: number;
  averageNightlyRate: number;
  baseSubtotal: number;
  roomSubtotal: number;
  seasonalAdjustment: number;
  appliedSeasons: string[];
  promoCode: string | null;
  promoName: string | null;
  discountAmount: number;
  promoError: string | null;
  taxAmount: number;
  totalAmount: number;
}

export interface PromptPayResponse {
  confirmationCode: string;
  promptPayId: string;
  merchantName: string;
  amount: number;
  payload: string;
}

export interface BookingPolicy {
  depositPercent: number;
  holdHours: number;
  freeCancelDays: number;
  lateCancelFeePercent: number;
  noShowFeePercent: number;
}

/** Null when the terms could not be loaded, so the page never shows made-up ones. */
export async function fetchBookingPolicy(): Promise<BookingPolicy | null> {
  try {
    const res = await fetch(`${API_URL}/api/v1/booking-policy`, { cache: 'no-store' });
    return res.ok ? await res.json() : null;
  } catch {
    return null;
  }
}

export function parseAmenities(json?: string): string[] {
  if (!json) return [];
  try {
    const parsed = JSON.parse(json);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function formatTHB(amount: number): string {
  return new Intl.NumberFormat('th-TH', {
    style: 'currency',
    currency: 'THB',
    maximumFractionDigits: 0,
  }).format(amount || 0);
}

export async function fetchRoomTypes(): Promise<RoomType[]> {
  try {
    const res = await fetch(`${API_URL}/api/v1/room-types`, { cache: 'no-store' });
    if (!res.ok) throw new Error('API error');
    return await res.json();
  } catch {
    return FALLBACK_ROOM_TYPES;
  }
}

export async function checkAvailability(
  checkIn: string,
  checkOut: string,
  guests: number
): Promise<AvailabilityItem[]> {
  const url = `${API_URL}/api/v1/availability?checkIn=${encodeURIComponent(checkIn)}&checkOut=${encodeURIComponent(checkOut)}&guests=${guests}`;
  const res = await fetch(url, { cache: 'no-store' });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่สามารถตรวจสอบห้องว่างได้' }));
    throw new Error(err.message || 'ไม่สามารถตรวจสอบห้องว่างได้');
  }
  return res.json();
}

export async function fetchPricingQuote(
  roomTypeId: number,
  checkIn: string,
  checkOut: string,
  promoCode?: string
): Promise<PricingQuote> {
  const params = new URLSearchParams({
    roomTypeId: String(roomTypeId),
    checkIn,
    checkOut,
  });
  if (promoCode && promoCode.trim()) params.set('promoCode', promoCode.trim());
  const res = await fetch(`${API_URL}/api/v1/pricing/quote?${params.toString()}`, { cache: 'no-store' });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่สามารถคำนวณราคาได้' }));
    throw new Error(err.message || 'ไม่สามารถคำนวณราคาได้');
  }
  return res.json();
}

export async function createPublicBooking(payload: {
  roomTypeId: number;
  checkInDate: string;
  checkOutDate: string;
  adults: number;
  children: number;
  firstName: string;
  lastName: string;
  email?: string;
  phone: string;
  idNumber?: string;
  nationality?: string;
  specialRequests?: string;
  promoCode?: string;
}) {
  const res = await fetch(`${API_URL}/api/v1/reservations/public`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่สามารถบันทึกการจองได้' }));
    throw new Error(err.message || 'ไม่สามารถบันทึกการจองได้');
  }
  return res.json();
}

export async function lookupReservation(code: string, phone: string) {
  const params = new URLSearchParams({ code, phone });
  const res = await fetch(`${API_URL}/api/v1/reservations/lookup?${params.toString()}`, {
    cache: 'no-store',
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่พบข้อมูลการจอง' }));
    throw new Error(err.message || 'ไม่พบข้อมูลการจอง');
  }
  return res.json();
}

export interface Nationality {
  code: string;
  nameTh: string;
  nameEn: string;
}

export interface OnlineCheckInState {
  open: boolean;
  opensOn: string;
  submittedAt: string | null;
  arrivalTime: string | null;
  guests: number;
}

export interface StayGuestInput {
  firstName: string;
  middleName: string;
  lastName: string;
  gender: string;
  nationality: string;
  idNumber: string;
  birthDate: string;
  phone: string;
}

export async function fetchNationalities(): Promise<Nationality[]> {
  const res = await fetch(`${API_URL}/api/v1/nationalities`);
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

/** The error carries the HTTP status, so the page can explain it in the guest's language. */
export async function submitOnlineCheckIn(payload: {
  code: string;
  phone: string;
  arrivalTime: string;
  guests: StayGuestInput[];
}): Promise<OnlineCheckInState> {
  const res = await fetch(`${API_URL}/api/v1/reservations/online-check-in`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      ...payload,
      arrivalTime: payload.arrivalTime || null,
      guests: payload.guests.map((g) => ({ ...g, birthDate: g.birthDate || null })),
    }),
  });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw Object.assign(new Error(body.message || `HTTP ${res.status}`), { status: res.status });
  return body;
}

export async function fetchPromptPayQr(code: string, amount?: number): Promise<PromptPayResponse> {
  const params = new URLSearchParams({ code });
  if (amount && amount > 0) params.set('amount', String(amount));
  const res = await fetch(`${API_URL}/api/v1/payments/promptpay-qr?${params.toString()}`, {
    cache: 'no-store',
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่สามารถสร้าง PromptPay QR ได้' }));
    throw new Error(err.message || 'ไม่สามารถสร้าง PromptPay QR ได้');
  }
  return res.json();
}

export async function submitPaymentSlip(payload: {
  confirmationCode: string;
  amount: number;
  method?: string;
  slipData: string;
  note?: string;
}) {
  const res = await fetch(`${API_URL}/api/v1/payments/public-slip`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({ message: 'ไม่สามารถส่งสลิปได้' }));
    throw new Error(err.message || 'ไม่สามารถส่งสลิปได้');
  }
  return res.json();
}

export const FALLBACK_ROOM_TYPES: RoomType[] = [
  {
    id: 1,
    code: 'STD',
    name: 'ห้องสแตนดาร์ด ซิตี้วิว',
    nameEn: 'Standard City View',
    description: 'ห้องพักดีไซน์ร่วมสมัย พร้อมวิวเมืองกรุงเทพฯ เตียงนุ่มสบาย เหมาะสำหรับนักเดินทางธุรกิจและคู่รัก',
    basePrice: 1800,
    maxAdults: 2,
    maxChildren: 1,
    sizeSqm: 28,
    bedType: '1 เตียงคิงไซส์ หรือ 2 เตียงเดี่ยว',
    imageUrl: 'https://images.unsplash.com/photo-1611892440504-42a792e24d32?auto=format&fit=crop&w=1200&q=80',
    amenitiesJson: '["Wi-Fi ความเร็วสูง","Smart TV 55 นิ้ว","มินิบาร์","เครื่องชงกาแฟ","ฝักบัวเรนชาวเวอร์"]',
  },
  {
    id: 2,
    code: 'DLX',
    name: 'ห้องดีลักซ์ พูลวิว',
    nameEn: 'Deluxe Pool View',
    description: 'ห้องพักกว้างขวางพร้อมระเบียงส่วนตัวมองเห็นสระว่ายน้ำแบบอินฟินิตี้ ตกแต่งโทนอบอุ่นหรูหรา',
    basePrice: 2800,
    maxAdults: 2,
    maxChildren: 2,
    sizeSqm: 38,
    bedType: '1 เตียงคิงไซส์',
    imageUrl: 'https://images.unsplash.com/photo-1590490360182-c33d57733427?auto=format&fit=crop&w=1200&q=80',
    amenitiesJson: '["Wi-Fi ความเร็วสูง","ระเบียงวิวสระ","อ่างอาบน้ำ","ชุดคลุมอาบน้ำ","อาหารเช้า 2 ท่าน"]',
  },
  {
    id: 3,
    code: 'EXE',
    name: 'ห้องเอ็กเซ็กคูทีฟ คลับ',
    nameEn: 'Executive Club Room',
    description: 'สิทธิ์เข้าใช้บริการคลับเลานจ์พร้อมเครื่องดื่มและของว่างยามเย็น เหมาะสำหรับการพักผ่อนระดับพรีเมียม',
    basePrice: 4200,
    maxAdults: 2,
    maxChildren: 2,
    sizeSqm: 46,
    bedType: '1 เตียงซูเปอร์คิงไซส์',
    imageUrl: 'https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?auto=format&fit=crop&w=1200&q=80',
    amenitiesJson: '["สิทธิ์เข้าคลับเลานจ์","เช็คอินส่วนตัว","อ่างอาบน้ำซีทรู","อาหารเช้า 2 ท่าน","ซักรีด 2 ชิ้น/วัน"]',
  },
  {
    id: 4,
    code: 'FAM',
    name: 'ห้องแฟมิลี สวีท',
    nameEn: 'Family Suite',
    description: 'พื้นที่ใช้สอยกว้างขวางแยกห้องนั่งเล่นและห้องนอน 2 โซน รองรับครอบครัวได้อย่างลงตัว',
    basePrice: 5500,
    maxAdults: 4,
    maxChildren: 2,
    sizeSqm: 65,
    bedType: '1 เตียงคิงไซส์ + 2 เตียงเดี่ยว',
    imageUrl: 'https://images.unsplash.com/photo-1566665797739-1674de7a421a?auto=format&fit=crop&w=1200&q=80',
    amenitiesJson: '["2 ห้องนอน","ห้องนั่งเล่นส่วนตัว","Smart TV 2 เครื่อง","เครื่องชงกาแฟแคปซูล","อาหารเช้า 4 ท่าน"]',
  },
  {
    id: 5,
    code: 'PRE',
    name: 'เพรสซิเดนเชียล สวีท',
    nameEn: 'Presidential Suite',
    description: 'ที่สุดแห่งความหรูหราบนชั้นสูงสุด พร้อมวิวพาโนรามา 270 องศา ห้องรับประทานอาหาร และบัตเลอร์ส่วนตัว',
    basePrice: 12000,
    maxAdults: 4,
    maxChildren: 2,
    sizeSqm: 110,
    bedType: '2 เตียงคิงไซส์',
    imageUrl: 'https://images.unsplash.com/photo-1631049307264-da0ec9d70304?auto=format&fit=crop&w=1200&q=80',
    amenitiesJson: '["บัตเลอร์ส่วนตัว 24 ชม.","วิวพาโนรามา 270°","จากุซซี่ส่วนตัว","รถรับ-ส่งสนามบิน","คลับเลานจ์"]',
  },
];
