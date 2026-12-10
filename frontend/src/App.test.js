import { render, screen } from "@testing-library/react";
import Button from "./components/common/Button";

test("renders Button component with label and loading state", () => {
  const { rerender } = render(<Button>Save Transaction</Button>);
  expect(screen.getByRole("button", { name: /Save Transaction/i })).toBeEnabled();

  rerender(<Button loading>Save Transaction</Button>);
  expect(screen.getByRole("button", { name: /Please wait/i })).toBeDisabled();
});
