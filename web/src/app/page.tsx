import { fetchRoomTypes } from '@/lib/api';
import HomeView from '@/components/HomeView';

export default async function HomePage() {
  const roomTypes = await fetchRoomTypes();
  return <HomeView roomTypes={roomTypes} />;
}
