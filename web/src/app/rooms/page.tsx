import { fetchRoomTypes } from '@/lib/api';
import RoomsView from '@/components/RoomsView';

export default async function RoomsPage() {
  const roomTypes = await fetchRoomTypes();
  return <RoomsView roomTypes={roomTypes} />;
}
