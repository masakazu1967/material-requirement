export type Status = 'pending' | 'approved' | 'returned' | 'withdrawn';
export type Lang = 'ja' | 'en';

export interface Me {
  employeeId: string;
  name: string;
  departmentId: string;
  roles: string[];
}

export interface Item {
  itemId: string;
  name: string;
  category: string;
  unit: string;
  identifier: string;
}

export interface Workflow {
  workflowId: string;
  name: string;
  accepting: boolean;
  stopReason?: string;
  approverNames?: string[];
}

export interface Page<T> {
  items: T[];
  page: number;
  totalPages: number;
}

export interface MyRequestRow {
  requestId: string;
  submittedAt: string;
  constructionNumber: string;
  firstItemName: string;
  lineCount: number;
  desiredDeliveryDate: string;
  status: Status;
}

export interface ApprovalRow {
  requestId: string;
  etag: string;
  applicantName?: string;
  constructionNumber: string;
  firstItemName: string;
  lineCount: number;
  desiredDeliveryDate: string;
}

export interface RequestDetail {
  requestId: string;
  status: Status;
  version: string;
  applicantName?: string;
  constructionNumber: string;
  desiredDeliveryDate: string;
  workflowName: string;
  lines: { itemName: string; unitName: string; quantity: number }[];
  decisions: { approverName?: string; result: string; reason?: string; decidedAt?: string }[];
}

export interface DraftLine {
  itemId: string;
  itemName: string;
  unit: string;
  quantity: string;
}

export interface Draft {
  constructionNumber: string;
  desiredDeliveryDate: string;
  workflowId: string;
  lines: DraftLine[];
}

export interface ProblemBody {
  type: string;
  title: string;
  status: number;
  messages?: { ja?: string; en?: string };
  errors?: { field: string; messages?: { ja?: string; en?: string } }[];
  conflict?: { currentStatus?: string; changedByName?: string };
}
