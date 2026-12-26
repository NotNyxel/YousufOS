import { Suspense, lazy, memo } from "react";

// The page is the games' lobby (src/party): the code to scan and the games.
const Party = lazy(() => import("../party/Party"));
function Games({ paused, onPlayingChange }) {
  return <Suspense fallback={null}><Party paused={paused} onPlayingChange={onPlayingChange} /></Suspense>;
}
export default memo(Games);
