-- ============================================================================
-- Grand Aurora Hotel Management System - Sample Seed Data
-- ============================================================================

INSERT INTO roles (code, name, description) VALUES
  ('ADMIN', 'ผู้ดูแลระบบ', 'สิทธิ์สูงสุดในการจัดการระบบและผู้ใช้งาน'),
  ('MANAGER', 'ผู้จัดการโรงแรม', 'จัดการรายงาน ราคาห้องพัก และการจอง'),
  ('RECEPTIONIST', 'พนักงานต้อนรับ (Front Desk)', 'จัดการเช็คอิน เช็คเอาท์ รับชำระเงิน และจองห้อง'),
  ('HOUSEKEEPING', 'แม่บ้าน / ซ่อมบำรุง', 'อัปเดตสถานะความสะอาดและงานซ่อมบำรุง'),
  ('CUSTOMER', 'ลูกค้า', 'จองห้องพักออนไลน์และตรวจสอบสถานะการจอง');

-- Passwords are seeded by Spring Boot DataInitializer with BCrypt
-- (admin/admin123, manager/manager123, frontdesk/front123, housekeeping/house123)

INSERT INTO room_types (code, name, name_en, description, base_price, max_adults, max_children, size_sqm, bed_type, image_url, amenities_json) VALUES
  ('STD', 'ห้องสแตนดาร์ด ซิตี้วิว', 'Standard City View', 'ห้องพักดีไซน์ร่วมสมัย พร้อมวิวเมืองกรุงเทพฯ เตียงนุ่มสบาย เหมาะสำหรับนักเดินทางธุรกิจและคู่รัก', 1800.00, 2, 1, 28, '1 เตียงคิงไซส์ หรือ 2 เตียงเดี่ยว', 'https://images.unsplash.com/photo-1611892440504-42a792e24d32?auto=format&fit=crop&w=1200&q=80', '["Wi-Fi ความเร็วสูง","ทีวี Smart TV 55 นิ้ว","มินิบาร์","เครื่องชงกาแฟ","ฝักบัวเรนชาวเวอร์"]'),
  ('DLX', 'ห้องดีลักซ์ พูลวิว', 'Deluxe Pool View', 'ห้องพักกว้างขวางพร้อมระเบียงส่วนตัวมองเห็นสระว่ายน้ำแบบอินฟินิตี้ ตกแต่งโทนอบอุ่นหรูหรา', 2800.00, 2, 2, 38, '1 เตียงคิงไซส์', 'https://images.unsplash.com/photo-1590490360182-c33d57733427?auto=format&fit=crop&w=1200&q=80', '["Wi-Fi ความเร็วสูง","ระเบียงส่วนตัววิวสระ","อ่างอาบน้ำ","ชุดคลุมอาบน้ำ","อาหารเช้าสำหรับ 2 ท่าน"]'),
  ('EXE', 'ห้องเอ็กเซ็กคูทีฟ คลับ', 'Executive Club Room', 'สิทธิ์เข้าใช้บริการคลับเลานจ์พร้อมเครื่องดื่มและของว่างยามเย็น เหมาะสำหรับการพักผ่อนระดับพรีเมียม', 4200.00, 2, 2, 46, '1 เตียงซูเปอร์คิงไซส์', 'https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?auto=format&fit=crop&w=1200&q=80', '["สิทธิ์เข้าคลับเลานจ์","เช็คอินส่วนตัว","อ่างอาบน้ำซีทรู","อาหารเช้าสำหรับ 2 ท่าน","บริการซักรีด 2 ชิ้น/วัน"]'),
  ('FAM', 'ห้องแฟมิลี สวีท', 'Family Suite', 'พื้นที่ใช้สอยกว้างขวางแยกห้องนั่งเล่นและห้องนอน 2 โซน รองรับครอบครัวได้อย่างลงตัว', 5500.00, 4, 2, 65, '1 เตียงคิงไซส์ + 2 เตียงเดี่ยว', 'https://images.unsplash.com/photo-1566665797739-1674de7a421a?auto=format&fit=crop&w=1200&q=80', '["2 ห้องนอน","ห้องนั่งเล่นส่วนตัว","สมาร์ททีวี 2 เครื่อง","เครื่องชงกาแฟแคปซูล","อาหารเช้าสำหรับ 4 ท่าน"]'),
  ('PRE', 'เพรสซิเดนเชียล สวีท', 'Presidential Suite', 'ที่สุดแห่งความหรูหราบนชั้นสูงสุด พร้อมวิวพาโนรามา 270 องศา ห้องรับประทานอาหาร และบัตเลอร์ส่วนตัว', 12000.00, 4, 2, 110, '2 เตียงคิงไซส์', 'https://images.unsplash.com/photo-1631049307264-da0ec9d70304?auto=format&fit=crop&w=1200&q=80', '["บัตเลอร์ส่วนตัว 24 ชม.","วิวพาโนรามา 270 องศา","จากุซซี่ส่วนตัว","รถรับ-ส่งสนามบิน","อาหารเช้าและคลับเลานจ์"]');

-- 20 Rooms across floors 2 to 5
INSERT INTO rooms (room_number, floor, room_type_id, status, housekeeping_status, notes) VALUES
  ('201', 2, (SELECT id FROM room_types WHERE code='STD'), 'AVAILABLE', 'CLEAN', 'ห้องมุมเงียบสงบ'),
  ('202', 2, (SELECT id FROM room_types WHERE code='STD'), 'OCCUPIED', 'CLEAN', ''),
  ('203', 2, (SELECT id FROM room_types WHERE code='STD'), 'AVAILABLE', 'DIRTY', 'รอแม่บ้านทำความสะอาด'),
  ('204', 2, (SELECT id FROM room_types WHERE code='STD'), 'RESERVED', 'CLEAN', 'แขกเข้าพักวันนี้'),
  ('205', 2, (SELECT id FROM room_types WHERE code='STD'), 'AVAILABLE', 'CLEAN', ''),
  ('301', 3, (SELECT id FROM room_types WHERE code='DLX'), 'AVAILABLE', 'CLEAN', 'ใกล้สระว่ายน้ำ'),
  ('302', 3, (SELECT id FROM room_types WHERE code='DLX'), 'OCCUPIED', 'CLEAN', ''),
  ('303', 3, (SELECT id FROM room_types WHERE code='DLX'), 'AVAILABLE', 'INSPECTING', 'กำลังตรวจความเรียบร้อย'),
  ('304', 3, (SELECT id FROM room_types WHERE code='DLX'), 'RESERVED', 'CLEAN', ''),
  ('305', 3, (SELECT id FROM room_types WHERE code='DLX'), 'OUT_OF_ORDER', 'DIRTY', 'แอร์ไม่เย็น รอช่างซ่อม'),
  ('401', 4, (SELECT id FROM room_types WHERE code='EXE'), 'AVAILABLE', 'CLEAN', 'วิวเมืองสวย'),
  ('402', 4, (SELECT id FROM room_types WHERE code='EXE'), 'OCCUPIED', 'CLEAN', ''),
  ('403', 4, (SELECT id FROM room_types WHERE code='EXE'), 'AVAILABLE', 'CLEAN', ''),
  ('404', 4, (SELECT id FROM room_types WHERE code='EXE'), 'RESERVED', 'CLEAN', ''),
  ('405', 4, (SELECT id FROM room_types WHERE code='EXE'), 'AVAILABLE', 'CLEANING', ''),
  ('501', 5, (SELECT id FROM room_types WHERE code='FAM'), 'AVAILABLE', 'CLEAN', 'ห้องครอบครัวขนาดใหญ่'),
  ('502', 5, (SELECT id FROM room_types WHERE code='FAM'), 'RESERVED', 'CLEAN', ''),
  ('503', 5, (SELECT id FROM room_types WHERE code='FAM'), 'AVAILABLE', 'CLEAN', ''),
  ('504', 5, (SELECT id FROM room_types WHERE code='PRE'), 'AVAILABLE', 'CLEAN', 'ห้องพักระดับพรีเมียม'),
  ('505', 5, (SELECT id FROM room_types WHERE code='PRE'), 'OCCUPIED', 'CLEAN', 'แขก VIP');
