import { useState } from "react";
import { Link, useNavigate, useLocation } from "react-router-dom";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import {
  ArrowRight,
  Eye,
  EyeOff,
  Mail,
  LockKeyhole,
  UserRound,
} from "lucide-react";
import { Brand, Problem } from "../../components/ui";
import { api, login, type Profile } from "../../services/api-client";

const schema = z.object({
  displayName: z.string().trim().max(80).optional(),
  email: z.email("Enter a valid email address").max(254),
  password: z.string().min(1, "Enter your password"),
});
export function Auth({
  registering,
  onLogin,
}: {
  registering: boolean;
  onLogin: (user: Profile) => void;
}) {
  const navigate = useNavigate();
  const location = useLocation();
  const [show, setShow] = useState(false),
    [problem, setProblem] = useState<unknown>();
  const {
    register,
    reset,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema) });
  const submit = handleSubmit(async (data) => {
    setProblem(undefined);
    try {
      if (registering) {
        if (!data.displayName)
          return setError("displayName", { message: "Enter a display name" });
        if (
          data.password.length < 12 ||
          new TextEncoder().encode(data.password).length > 72
        )
          return setError("password", {
            message: "Use at least 12 characters and at most 72 UTF-8 bytes.",
          });
        await api("/auth/register", "POST", data);
        reset();
        setShow(false);
        navigate("/login", { replace: true, state: { registered: true } });
      } else onLogin(await login(data.email, data.password));
    } catch (e) {
      setProblem(e);
    }
  });
  return (
    <div className="auth">
      <aside className="cover">
        <Brand />
        <div className="pitch">
          <span className="eyebrow">Developer workspace</span>
          <h1>
            One home for
            <br />
            your <em>API teams.</em>
          </h1>
          <p>
            Organize workspaces, manage access and follow every membership
            change.
          </p>
        </div>
        <svg viewBox="0 0 500 245" aria-hidden="true">
          <defs>
            <pattern
              id="dots"
              width="16"
              height="16"
              patternUnits="userSpaceOnUse"
            >
              <circle cx="2" cy="2" r="1" fill="#99ffdb" opacity=".3" />
            </pattern>
          </defs>
          <rect width="500" height="245" fill="url(#dots)" />
          {[0, 1, 2, 3, 4, 5, 6, 7, 8].map((i) => (
            <path
              key={i}
              d={`M-30 ${160 + i * 8} C90 ${160 + i * 8} 125 ${24 + i * 6} 232 ${95 + i * 7} S390 ${180 + i * 9} 530 ${10 + i * 10}`}
              stroke="#59edbb"
              strokeOpacity={0.93 - i * 0.08}
              fill="none"
              strokeWidth="1.5"
            />
          ))}
          {[
            [85, 125],
            [232, 95],
            [365, 157],
            [448, 89],
          ].map(([x, y]) => (
            <g key={x}>
              <circle cx={x} cy={y} r="12" fill="#59edbb" opacity=".18" />
              <circle cx={x} cy={y} r="5" fill="#7fffd4" />
            </g>
          ))}
        </svg>
      </aside>
      <main>
        <div className="mobileBrand">
          <Brand />
        </div>
        <div className="authform">
          <h1>{registering ? "Create account" : "Welcome back"}</h1>
          {!registering && location.state?.registered && (
            <p role="status">Account created. Sign in to continue.</p>
          )}
          <p>
            {registering
              ? "Set up your API Nexus profile."
              : "Sign in to your API Nexus workspace."}
          </p>
          <form className="stack" onSubmit={submit} noValidate>
            {registering && (
              <label>
                Display name
                <div className="field">
                  <UserRound />
                  <input
                    autoComplete="name"
                    placeholder="Alex Morgan"
                    {...register("displayName")}
                  />
                </div>
                <small>{errors.displayName?.message}</small>
              </label>
            )}
            <label>
              Email address
              <div className="field">
                <Mail />
                <input
                  type="email"
                  placeholder="you@example.com"
                  autoComplete="email"
                  {...register("email")}
                />
              </div>
              <small>{errors.email?.message}</small>
            </label>
            <label>
              Password
              <div className="field">
                <LockKeyhole />
                <input
                  type={show ? "text" : "password"}
                  autoComplete={
                    registering ? "new-password" : "current-password"
                  }
                  placeholder={
                    registering
                      ? "At least 12 characters"
                      : "Enter your password"
                  }
                  {...register("password")}
                />
                <button
                  type="button"
                  className="icon"
                  onClick={() => setShow(!show)}
                  aria-label={show ? "Hide password" : "Show password"}
                >
                  {show ? <EyeOff /> : <Eye />}
                </button>
              </div>
              <small>{errors.password?.message}</small>
            </label>
            {problem != null && <Problem error={problem} />}
            <button className="primary" disabled={isSubmitting}>
              {isSubmitting
                ? "Please wait…"
                : registering
                  ? "Create account"
                  : "Sign in"}
              <ArrowRight />
            </button>
          </form>
          <p className="center">
            {registering ? "Already registered? " : "New to API Nexus? "}
            <Link to={registering ? "/login" : "/register"}>
              {registering ? "Sign in" : "Create account"}
            </Link>
          </p>
        </div>
      </main>
    </div>
  );
}
