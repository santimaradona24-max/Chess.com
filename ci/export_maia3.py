"""Pinned offline export of the official Maia-3 5M policy/value graph."""
import argparse
import os
import sys
import tempfile
from pathlib import Path
from unittest.mock import patch

# This exporter does not import ONNX Runtime. Keep upstream telemetry/download
# off even if a future dependency brings optional runtime code into scope.
os.environ['ORT_DISABLE_TELEMETRY']='1'
os.environ['HF_HUB_DISABLE_TELEMETRY']='1'
os.environ['HF_HUB_OFFLINE']='1'
os.environ['TRANSFORMERS_OFFLINE']='1'

import numpy as np
import onnx
import torch

EXPECTED_INPUT=[('tokens',1,[1,64,96]),('self_elo',7,[1]),('opponent_elo',7,[1])]
EXPECTED_OUTPUT=[('move_logits',1,[1,4352]),('value_logits',1,[1,3]),('ponder',1,[1])]
PROBES=(
    'position startpos',
    'position startpos moves e2e4 e7e5 g1f3 b8c6 f1c4',
    'position fen 7k/P7/7K/8/8/8/8/8 w - - 0 1',
    'position fen 8/8/8/8/8/7k/p7/7K b - - 0 1',
)

def rms_norm(x, normalized_shape, weight=None, eps=None):
    """Exact float32 RMSNorm math phrased as stock ONNX opset-17 operators."""
    dims=tuple(range(-len(normalized_shape),0))
    epsilon=torch.finfo(x.dtype).eps if eps is None else eps
    y=x*torch.rsqrt(torch.mean(x*x,dim=dims,keepdim=True)+epsilon)
    return y if weight is None else y*weight

def tensor_shape(v):
    p=v.type.tensor_type
    return (v.name,p.elem_type,[d.dim_value for d in p.shape.dim])

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--maia-source',required=True,type=Path)
    p.add_argument('--checkpoint',required=True,type=Path)
    p.add_argument('--output',required=True,type=Path)
    p.add_argument('--skip-reference-parity',action='store_true',
                   help='Fast checker-only mode; private CI should retain parity validation.')
    args=p.parse_args()
    sys.path.insert(0,str(args.maia_source.resolve(strict=True)))
    from maia3.dataset import get_legal_moves_mask
    from maia3.uci import Maia3UCIEngine,parse_args
    torch.set_num_threads(2)
    torch.set_num_interop_threads(1)
    engine=Maia3UCIEngine(parse_args([
        '--model','5m','--checkpoint-path',str(args.checkpoint.resolve(strict=True)),
        '--device','cpu','--no-use-amp','--use-uci-history']))
    engine.ensure_model_loaded()   # upstream defaults to safe weights_only=True
    def tokens():
        return engine._tokens_from_history(engine.history).unsqueeze(0)[:,:,:96].contiguous()
    self_elo=torch.tensor([1800],dtype=torch.int64)
    opponent_elo=torch.tensor([1600],dtype=torch.int64)
    target=args.output
    target.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as scratch:
        temporary=Path(scratch)/'model.onnx'
        with patch('torch.nn.functional.rms_norm',rms_norm):
            torch.onnx.export(engine.model,(tokens(),self_elo,opponent_elo),str(temporary),
                opset_version=17,input_names=[x[0] for x in EXPECTED_INPUT],
                output_names=[x[0] for x in EXPECTED_OUTPUT],dynamo=False)
        graph=onnx.load(str(temporary),load_external_data=False)
        onnx.checker.check_model(graph)
        assert [tensor_shape(v) for v in graph.graph.input]==EXPECTED_INPUT
        assert [tensor_shape(v) for v in graph.graph.output]==EXPECTED_OUTPUT
        assert all(x.data_location!=onnx.TensorProto.EXTERNAL for x in graph.graph.initializer)
        assert all(x.domain in ('','ai.onnx') for x in graph.opset_import)
        peak_error=0
        if not args.skip_reference_parity:
            from onnx.reference import ReferenceEvaluator
            local=ReferenceEvaluator(graph)
            for probe in PROBES:
                engine.cmd_position(probe)
                x=tokens()
                with torch.inference_mode():
                    expected=[y.numpy() for y in engine.model(x,self_elo,opponent_elo)]
                got=local.run(None,{'tokens':x.numpy(),'self_elo':self_elo.numpy(),
                                    'opponent_elo':opponent_elo.numpy()})
                for a,b in zip(expected,got):
                    np.testing.assert_allclose(a,b,rtol=1e-4,atol=1e-4,err_msg=probe)
                    peak_error=max(peak_error,float(np.max(np.abs(a-b))))
                legal=get_legal_moves_mask(engine.board,engine.all_moves_dict).numpy()
                def rank(x):
                    return np.argsort(-np.where(legal,x[0],-np.inf))[:min(3,int(legal.sum()))].tolist()
                assert rank(got[0])==rank(expected[0]),probe
        temporary.replace(target)
    print(f'Latest verified export: {target.name}, {target.stat().st_size:,} bytes; ONNX opset 17.')
    if not args.skip_reference_parity:
        print(f'{len(PROBES)} offline reference/parity probes OK; max absolute error {peak_error:.6g}; legal top-3 order unchanged.')

if __name__=='__main__':
    main()
