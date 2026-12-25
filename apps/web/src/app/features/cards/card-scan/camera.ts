/** The name of the error that browsers give when there is no camera. */
export const NO_CAMERA = 'NotFoundError';

const NO_CAMERA_MESSAGE = 'No camera is available. Type the card number instead.';

const PROBLEMS = new Map([
  [
    'NotAllowedError',
    'We need access to your camera. Allow it in your browser settings, or type the card number instead.',
  ],
  [NO_CAMERA, NO_CAMERA_MESSAGE],
  // Safari gives this one instead, as we never ask for anything a camera must have.
  ['OverconstrainedError', NO_CAMERA_MESSAGE],
]);

/** Starts the rear camera, or another one when there is none. Asks the user for permission. */
export async function openCamera(): Promise<MediaStream> {
  // Browsers leave `mediaDevices` out on an insecure (plain HTTP) page.
  const mediaDevices: MediaDevices | undefined = navigator.mediaDevices;
  if (!mediaDevices) {
    throw new DOMException('Camera access is not available', NO_CAMERA);
  }
  return mediaDevices.getUserMedia({
    // A high resolution, because the bars of a card at reading distance are thin.
    video: {
      facingMode: 'environment',
      width: { ideal: 1920 },
      height: { ideal: 1080 },
    },
  });
}

export function stopCamera(stream: MediaStream | null): void {
  stream?.getTracks().forEach((track) => track.stop());
}

/** What to tell the user when scanning fails. */
export function describeScanError(error: unknown): string {
  // Not `instanceof DOMException`: Safari's OverconstrainedError is not one.
  const name = (error as Partial<Error> | undefined)?.name ?? '';
  return (
    PROBLEMS.get(name) ??
    'The scanner could not be started. Try again, or type the card number instead.'
  );
}
