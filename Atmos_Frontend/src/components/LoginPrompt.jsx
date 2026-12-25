import { useUI } from "../context/UIContext";
import ClayButton from "./ClayButton";

// Shown when someone opens a private page, for example from an email, without being logged in
export default function LoginPrompt({ title, text }) {
  const { dispatch } = useUI();
  return (
    <div className="bg-void min-h-screen flex flex-col items-center justify-center px-6 text-center text-text-primary">
      <h1 className="text-4xl font-display font-bold mb-3">{title}</h1>
      <p className="text-text-secondary mb-8">{text}</p>
      <ClayButton variant="primary" onClick={() => dispatch({ type: "SET_AUTH_MODAL", payload: true })}>Log in</ClayButton>
    </div>
  );
}
